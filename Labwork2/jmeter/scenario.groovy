import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration

def base = props.getProperty('baseUrl', 'http://127.0.0.1:8082')
def state = props.get('lab2Run')
def phase = Parameters
def result = SampleResult

def client = { ->
    HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
        .connectTimeout(Duration.ofSeconds(5)).build()
}

def request = { session, method, path, body = null, type = null ->
    def builder = HttpRequest.newBuilder(URI.create(base + '/api' + path)).timeout(Duration.ofSeconds(20))
    if (type) builder.header('Content-Type', type)
    if (session.token && method != 'GET') builder.header(session.header, session.token)
    def publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)
    def response = session.http.send(builder.method(method, publisher).build(), HttpResponse.BodyHandlers.ofString())
    def content = response.headers().firstValue('content-type').orElse('')
    def data = content.contains('json') && response.body() ? new JsonSlurper().parseText(response.body()) : null
    [code: response.statusCode(), data: data, body: response.body()]
}

def demand = { response, int wanted ->
    assert response.code == wanted : "HTTP $wanted expected, received $response.code with $response.body"
    response.data
}

def sessionToken = { session ->
    def data = demand(request(session, 'GET', '/session'), 200)
    session.header = data.csrfHeader
    session.token = data.csrfToken
    data
}

def login = { account ->
    def password = System.getenv('LAB2_' + account.toUpperCase(Locale.ROOT) + '_PASSWORD')
    assert password : "Missing password for $account"
    def session = [http: client()]
    sessionToken(session)
    def encoded = URLEncoder.encode(password, StandardCharsets.UTF_8)
    demand(request(session, 'POST', '/login', "username=$account&password=$encoded",
            'application/x-www-form-urlencoded'), 204)
    assert sessionToken(session).username == account
    session
}

def groupBody = { name, version = null ->
    def data = [name: name, admissionYear: 2026, campusCode: 'KRON',
        semesterEnum: 'SECOND', formOfEducation: 'FULL_TIME_EDUCATION',
        expelledStudents: 1, averageMark: 4, shouldBeExpelled: 1, coordinates: [x: 1, y: 2]]
    if (version != null) data.version = version
    JsonOutput.toJson(data)
}

def create = { session, name ->
    demand(request(session, 'POST', '/study-groups', groupBody(name), 'application/json'), 200)
}

def raceTarget = { session, name ->
    // JsonSlurper maps initialize lazily and cannot be shared by the race threads.
    def group = create(session, name)
    [id: group.id, version: group.version].asImmutable()
}

def list = { session, name ->
    def encoded = URLEncoder.encode(name.toString(), StandardCharsets.UTF_8)
    demand(request(session, 'GET', '/study-groups?name=' + encoded), 200)
}

def row = { name ->
    """[[groups]]
name = "$name"
admissionYear = 2026
semesterEnum = "SECOND"
formOfEducation = "FULL_TIME_EDUCATION"
campusCode = "KRON"
expelledStudents = 1
shouldBeExpelled = 1
averageMark = 4
coordinates = { x = 1, y = 2 }
"""
}

def importFile = { session, toml ->
    def boundary = 'lab2-' + UUID.randomUUID()
    def body = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"groups.toml\"\r\n" +
        "Content-Type: application/toml\r\n\r\n$toml\r\n--$boundary--\r\n"
    request(session, 'POST', '/imports', body, "multipart/form-data; boundary=$boundary")
}

def nestedPerson = { name ->
    """[groups.groupAdmin]
name = "$name"
hairColor = "BROWN"
birthday = "2001-04-12"
location = { x = 1.5, y = 2, name = "Кампус" }
"""
}

def raceUpdate = { session, group, name ->
    request(session, 'PUT', '/study-groups/' + group.id, groupBody(name, group.version), 'application/json')
}

try {
    switch (phase) {
        case 'prepare':
            state = new java.util.concurrent.ConcurrentHashMap()
            props.put('lab2Run', state)
            state.prefix = 'jmeter-' + UUID.randomUUID().toString().substring(0, 10)
            def admin = login('admin')
            assert sessionToken(admin).admin
            state.putTarget = raceTarget(admin, state.prefix + '-put')
            state.deleteTarget = raceTarget(admin, state.prefix + '-delete')
            assert demand(request(admin, 'GET', '/study-groups/' + state.putTarget.id), 200).id == state.putTarget.id
            break

        case 'unique':
        case 'update':
        case 'update-delete':
        case 'create-import':
            int thread = ctx.getThreadNum()
            def actor = vars.getObject('actor')
            assert actor : 'Race session was not prepared'
            def response
            if (phase == 'create-import') {
                def name = state.prefix + '-mixed'
                if (thread == 0) {
                    response = request(actor, 'POST', '/study-groups', groupBody(name), 'application/json')
                    assert response.code in [200, 409] : response.body
                } else {
                    def first = state.prefix + '-first'
                    response = importFile(actor, row(first) + nestedPerson(first) + row(name))
                    assert response.code in [201, 400] : response.body
                    assert response.data?.id
                    state.mixedImport = response.data
                }
            } else if (phase == 'unique') {
                response = request(actor, 'POST', '/study-groups', groupBody(state.prefix + '-unique'), 'application/json')
                assert response.code in [200, 409] : response.body
            } else if (phase == 'update') {
                response = raceUpdate(actor, state.putTarget, state.prefix + '-put-' + thread)
                assert response.code in [200, 409] : response.body
            } else if (thread == 0) {
                response = raceUpdate(actor, state.deleteTarget, state.prefix + '-updated')
                assert response.code in [200, 404, 409] : response.body
            } else {
                response = request(actor, 'DELETE',
                    '/study-groups/' + state.deleteTarget.id + '?version=' + state.deleteTarget.version)
                assert response.code in [200, 404, 409] : response.body
            }
            state.put(phase + thread, response.code)
            result.setResponseMessage('Observed HTTP ' + response.code)
            break

        case 'login-race':
            def thread = ctx.getThreadNum()
            vars.putObject('actor', login(thread == 0 ? 'admin' : 'admin2'))
            break

        case 'verify':
            def admin = login('admin')
            def user1 = login('user1')
            def user2 = login('user2')
            assert !sessionToken(user1).admin
            def wrongPart = '--lab2\r\nContent-Disposition: form-data; name="other"\r\n\r\nvalue\r\n--lab2--\r\n'
            demand(request(user1, 'POST', '/imports', wrongPart, 'multipart/form-data; boundary=lab2'), 400)
            assert [state.unique0, state.unique1].sort() == [200, 409]
            assert list(admin, state.prefix + '-unique').total == 1
            assert [state.update0, state.update1].sort() == [200, 409]
            def edited = demand(request(admin, 'GET', '/study-groups/' + state.putTarget.id), 200)
            assert edited.name == state.prefix + '-put-' + (state.update0 == 200 ? '0' : '1')
            assert edited.version > state.putTarget.version
            assert [state['update-delete0'], state['update-delete1']] in [[200, 409], [404, 200]]
            def survivor = request(admin, 'GET', '/study-groups/' + state.deleteTarget.id)
            if (state['update-delete0'] == 200) {
                def saved = demand(survivor, 200)
                assert saved.name == state.prefix + '-updated'
                assert saved.version > state.deleteTarget.version
            } else {
                demand(survivor, 404)
            }

            assert [state['create-import0'], state['create-import1']] in [[200, 400], [409, 201]]
            assert list(admin, state.prefix + '-mixed').total == 1
            def history = demand(request(admin, 'GET', '/imports/' + state.mixedImport.id), 200)
            def firstName = state.prefix + '-first'
            def firstRows = list(admin, firstName)
            def nestedPeople = demand(request(admin, 'GET', '/persons'), 200).findAll { it.name == firstName }
            if (state['create-import1'] == 201) {
                assert history.status == 'SUCCESS' && history.addedCount == 2
                assert firstRows.total == 1 && nestedPeople.size() == 1
                assert firstRows.data[0].groupAdmin.location.name == 'Кампус'
            } else {
                assert history.status == 'FAILED' && history.addedCount == null
                assert history.detail.contains('Запись 2')
                assert firstRows.total == 0 && nestedPeople.empty
            }

            def successName = state.prefix + '-import'
            def nested = '''[groups.groupAdmin]
name = "Ответственный"
hairColor = "BROWN"
birthday = "2001-04-12"
location = { x = 1.5, y = 2, name = "Кампус" }
'''
            def imported = demand(importFile(user1, row(successName) + nested + row(successName + '-second')), 201)
            assert imported.status == 'SUCCESS' && imported.addedCount == 2
            def importedGroup = list(admin, successName).data[0]
            assert importedGroup.groupAdmin.location.name == 'Кампус'
            def failed = demand(importFile(user2, row(state.prefix + '-rollback') + row(successName)), 400)
            assert failed.status == 'FAILED' && failed.addedCount == null
            assert list(admin, state.prefix + '-rollback').total == 0
            demand(request(user2, 'GET', '/imports/' + imported.id), 404)
            demand(request(user1, 'GET', '/imports/' + failed.id), 404)
            assert demand(request(admin, 'GET', '/imports/' + imported.id), 200).username == 'user1'
            assert demand(request(admin, 'GET', '/imports/' + failed.id), 200).username == 'user2'
            assert demand(request(user1, 'GET', '/imports'), 200).data.every { it.username == 'user1' }

            def disposable = create(user1, state.prefix + '-crud')
            def changed = demand(raceUpdate(user1, disposable, state.prefix + '-crud-edited'), 200)
            demand(request(user1, 'DELETE', "/study-groups/${changed.id}?version=${changed.version}"), 200)
            demand(request(user1, 'GET', '/study-groups/' + changed.id), 404)
            break

        default:
            throw new IllegalArgumentException('Unknown scenario ' + phase)
    }
    result.setSuccessful(true)
    result.setResponseCode('200')
} catch (Exception | AssertionError error) {
    log.error('Labwork2 scenario failed: ' + phase, error)
    result.setSuccessful(false)
    result.setResponseCode('500')
    result.setResponseMessage(error.message ?: error.class.simpleName)
}
