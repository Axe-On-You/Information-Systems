package com.lab;

import com.lab.config.JpaConfig;
import com.lab.controller.PersonController;
import com.lab.controller.GroupRequest;
import com.lab.controller.PersonRequest;
import com.lab.repository.StudyGroupSpecifications.GroupFilter;
import com.lab.controller.StudyGroupController;
import com.lab.model.*;
import com.lab.repository.*;
import com.lab.service.*;
import jakarta.persistence.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.MockMultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.transaction.*;
import org.springframework.transaction.support.*;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/** Runs against a dedicated, disposable PostgreSQL database; never use production data. */
@EnabledIfEnvironmentVariable(named = "LAB2_INTEGRATION_TESTS", matches = "true")
class PersistenceIntegrationTest {
    static AnnotationConfigApplicationContext context;
    static EntityManagerFactory emf;
    static TransactionTemplate tx;
    static PersonDao persons;
    static StudyGroupDao groups;
    static StudyGroupService groupService;
    static PersonService personService;

    @BeforeAll static void start() {
        context = new AnnotationConfigApplicationContext(JpaConfig.class);
        emf = context.getBean(EntityManagerFactory.class);
        tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        persons = context.getBean(PersonDao.class);
        groups = context.getBean(StudyGroupDao.class);
        groupService = context.getBean(StudyGroupService.class);
        personService = context.getBean(PersonService.class);
    }

    @AfterAll static void close() { if (context != null) context.close(); }

    @BeforeEach void clean() throws Exception {
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("TRUNCATE import_operation, study_group, person, coordinates, location RESTART IDENTITY CASCADE");
        }
        emf.getCache().evictAll();
    }

    static Connection connection() throws SQLException {
        return DriverManager.getConnection(System.getenv("DB_URL"), System.getenv("DB_USER"), System.getenv("DB_PASSWORD"));
    }

    static Person person(String name) {
        Person p = new Person(); p.setName(name); p.setHairColor(Color.BLACK);
        p.setBirthday(LocalDate.of(2000, 1, 1)); p.setNationality(Country.ITALY);
        Location l = new Location(); l.setX(1.5); l.setY(2); l.setName("Campus"); p.setLocation(l);
        return p;
    }

    static StudyGroup group(String name, Long students, Person admin) {
        StudyGroup g = new StudyGroup(); g.setName(name); g.setStudentsCount(students);
        g.setExpelledStudents(1L); g.setTransferredStudents(1); g.setShouldBeExpelled(1);
        g.setAverageMark(5L); g.setFormOfEducation(FormOfEducation.FULL_TIME_EDUCATION);
        g.setSemesterEnum(Semester.SECOND); g.setAdmissionYear(2026); g.setCampusCode("KRON"); g.setGroupAdmin(admin);
        Coordinates c = new Coordinates(); c.setX(3L); c.setY(4L); g.setCoordinates(c);
        return g;
    }

    @Test void personCrudPreservesNationalityComparisonAndOrphanRemoval() {
        Person p = personService.save(person("Alpha"));
        assertTrue(p.getId() > 0); assertEquals(Country.ITALY, personService.findById(p.getId()).getNationality());
        Long oldLocation = p.getLocation().getId();
        p.setNationality(Country.CHINA); p.setLocation(null);
        Person updated = personService.save(p);
        assertEquals(Country.CHINA, personService.findById(updated.getId()).getNationality());
        assertTrue(updated.compareTo(person("Beta")) < 0);
        assertEquals(0L, tx.execute(s -> em().createQuery("select count(l) from Location l where l.id = :id", Long.class).setParameter("id", oldLocation).getSingleResult()).longValue());
        personService.delete(p.getId()); assertTrue(persons.findById(p.getId()).isEmpty());
    }

    @Test void generatedIdsLifecycleAndCascadesWork() {
        StudyGroup g = saveGroup(group("Alpha", 10L, null));
        assertTrue(g.getId() > 0); assertNotNull(g.getCreationDate()); assertTrue(g.getCoordinates().getId() > 0);
        var created = g.getCreationDate(); Long coordinateId = g.getCoordinates().getId();
        g.setName("Changed"); updateGroup(g);
        emf.getCache().evictAll(); assertTrue(Math.abs(java.time.Duration.between(created, groupService.findById(g.getId()).getCreationDate()).toNanos()) < 1000);
        groupService.delete(g.getId(), groupService.findById(g.getId()).getVersion());
        assertEquals(0L, tx.execute(s -> em().createQuery("select count(c) from Coordinates c where c.id=:id", Long.class).setParameter("id", coordinateId).getSingleResult()).longValue());
    }

    @Test void specificationFiltersCountPagingAndNullableAdminSortingAgree() {
        Person admin = personService.save(person("Admin"));
        saveGroup(group("Alpha", 10L, admin)); saveGroup(group("Alphabet", 20L, null));
        Map<String,String> filter = Map.of("name", "Alpha");
        assertEquals(1, groupService.findAll(GroupFilter.fromParameters(filter), 1, 10, "id", true).getNumberOfElements());
        assertEquals(1, groupService.findAll(GroupFilter.fromParameters(filter), 1, 10, "id", true).getTotalElements());
        assertEquals(1, groupService.findAll(GroupFilter.fromParameters(Map.of("groupAdmin.name", "Admin")), 1, 10, "id", true).getTotalElements());
        assertEquals(2, groupService.findAll(GroupFilter.fromParameters(Map.of()), 1, 10, "groupAdmin.name", true).getNumberOfElements());
        assertEquals("Alphabet", groupService.findAll(GroupFilter.fromParameters(Map.of()), 2, 1, "id", true).getContent().get(0).getName());
        assertEquals(2, groupService.findAll(GroupFilter.fromParameters(Map.of("semesterEnum", "SECOND")), 1, 1, "id", true).getTotalElements());
        assertEquals(0, groupService.findAll(GroupFilter.fromParameters(Map.of("name", "Al")), 1, 10, "id", true).getTotalElements());
        assertEquals(2, groupService.findAll(GroupFilter.fromParameters(Map.of("formOfEducation", "FULL_TIME_EDUCATION")), 1, 10, "id", true).getTotalElements());
        var beyondLast = groupService.findAll(GroupFilter.fromParameters(Map.of()), 3, 1, "id", true);
        assertTrue(beyondLast.isEmpty());
        assertEquals(2, beyondLast.getTotalElements());
        assertThrows(IllegalArgumentException.class, () -> groupService.findAll(GroupFilter.fromParameters(Map.of("semesterEnum", "BAD")), 1, 10, "id", true));
    }

    @Test void serviceOperationsAndLinkedPersonDeletionRespectRules() {
        Person a = personService.save(person("Alpha")); Person b = personService.save(person("Beta"));
        StudyGroup source = saveGroup(group("Source", 10L, a));
        StudyGroup target = saveGroup(group("Target", 5L, b));
        assertEquals(1, groupService.countByGroupAdmin(a.getId()));
        assertEquals(2, groupService.countByShouldBeExpelledGreaterThan(0));
        assertEquals(1, groupService.findByGroupAdminLessThan(b.getId()).size());
        assertThrows(IllegalStateException.class, () -> personService.delete(a.getId()));
        assertThrows(IllegalArgumentException.class, () -> groupService.transferStudents(source.getId(), source.getId()));
        groupService.transferStudents(source.getId(), target.getId());
        assertNull(groupService.findById(source.getId()).getStudentsCount());
        assertEquals(15L, groupService.findById(target.getId()).getStudentsCount());
        groupService.expelAllStudents(target.getId());
        assertNull(groupService.findById(target.getId()).getStudentsCount());
        assertEquals(16L, groupService.findById(target.getId()).getExpelledStudents());
    }

    @Test void transferRollsBackBothGroupsWhenDatabaseRejectsTargetUpdate() throws Exception {
        StudyGroup source = saveGroup(group("Source", 10L, null));
        StudyGroup target = saveGroup(group("Target", 5L, null));
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("ALTER TABLE study_group ADD CONSTRAINT test_target_limit CHECK (id <> " + target.getId() + " OR students_count <= 5)");
        }
        try {
            assertThrows(RuntimeException.class, () -> groupService.transferStudents(source.getId(), target.getId()));
            emf.getCache().evictAll();
            assertEquals(10L, groupService.findById(source.getId()).getStudentsCount());
            assertEquals(5L, groupService.findById(target.getId()).getStudentsCount());
        } finally {
            try (Connection c = connection(); Statement s = c.createStatement()) { s.execute("ALTER TABLE study_group DROP CONSTRAINT test_target_limit"); }
        }
    }

    @Test void createRejectsServerAssignedFieldsAndAcceptsAnExistingAdmin() {
        var people = new PersonController(personService);
        var collection = new StudyGroupController(groupService);
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        var person = mapper.valueToTree(person("Original"));
        Person admin = people.create(mapper.treeToValue(person, PersonRequest.class));
        var json = mapper.valueToTree(group("Original", 2L, null));
        ((tools.jackson.databind.node.ObjectNode) json).putObject("groupAdmin").put("id", admin.getId());
        StudyGroup original = collection.create(mapper.treeToValue(json, GroupRequest.class));

        var personWithId = (tools.jackson.databind.node.ObjectNode) person.deepCopy();
        personWithId.put("id", admin.getId());
        assertThrows(IllegalArgumentException.class,
                () -> people.create(mapper.treeToValue(personWithId, PersonRequest.class)));
        var personWithLocationId = (tools.jackson.databind.node.ObjectNode) person.deepCopy();
        ((tools.jackson.databind.node.ObjectNode) personWithLocationId.get("location"))
                .put("id", admin.getLocation().getId());
        assertThrows(IllegalArgumentException.class,
                () -> people.create(mapper.treeToValue(personWithLocationId, PersonRequest.class)));

        for (String field : List.of("id", "version", "coordinates.id", "creationDate")) {
            var rejected = (tools.jackson.databind.node.ObjectNode) json.deepCopy();
            switch (field) {
                case "coordinates.id" -> ((tools.jackson.databind.node.ObjectNode) rejected.get("coordinates"))
                        .put("id", original.getCoordinates().getId());
                case "creationDate" -> rejected.put("creationDate", original.getCreationDate().toString());
                default -> rejected.put(field, 1);
            }
            assertThrows(IllegalArgumentException.class,
                    () -> collection.create(mapper.treeToValue(rejected, GroupRequest.class)));
        }

        assertEquals(1L, persons.count());
        assertEquals(1L, groups.count());
        assertEquals("Original", groupService.findById(original.getId()).getName());
        assertEquals(admin.getId(), original.getGroupAdmin().getId());
    }

    @Test void simultaneousTransfersPreserveBothContributions() throws Exception {
        long left = saveGroup(group("Left", 3L, null)).getId();
        long right = saveGroup(group("Right", 7L, null)).getId();
        long target = saveGroup(group("Target", 2L, null)).getId();
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var transfers = new ArrayList<Future<Void>>();
            for (long source : List.of(left, right)) {
                transfers.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    groupService.transferStudents(source, target);
                    return null;
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (var transfer : transfers) transfer.get(10, TimeUnit.SECONDS);
            emf.getCache().evictAll();
            assertEquals(12L, groupService.findById(target).getStudentsCount());
            assertNull(groupService.findById(left).getStudentsCount());
            assertNull(groupService.findById(right).getStudentsCount());
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test void databaseConstraintsRejectInvalidDirectSql() throws Exception {
        StudyGroup g = saveGroup(group("Valid", 10L, null));
        for (String assignment : List.of("id = -1", "name = '  '", "students_count = 0", "expelled_students = 0", "transferred_students = 0", "should_be_expelled = 0", "average_mark = 0")) {
            try (Connection c = connection(); Statement s = c.createStatement()) {
                assertThrows(SQLException.class, () -> s.executeUpdate("UPDATE study_group SET " + assignment + " WHERE id = " + g.getId()), assignment);
            }
        }
        Person p = personService.save(person("Valid"));
        try (Connection c = connection(); Statement s = c.createStatement()) {
            assertThrows(SQLException.class, () -> s.executeUpdate("UPDATE person SET name = '  ' WHERE id = " + p.getId()));
        }
    }

    @Test void readOnlyIsAHintAndRequiredUsesTheOuterTransaction() {
        StudyGroup g = saveGroup(group("Original", 10L, null));
        TransactionTemplate read = new TransactionTemplate(context.getBean(PlatformTransactionManager.class)); read.setReadOnly(true);
        read.executeWithoutResult(status -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            assertEquals(FlushModeType.AUTO, em().getFlushMode());
            assertEquals("off", em().createNativeQuery("SHOW transaction_read_only").getSingleResult());
            assertEquals(1, em().createNativeQuery("UPDATE study_group SET name='Temporary' WHERE id=" + g.getId()).executeUpdate());
            // Spring Data save(REQUIRED) joins the outer readOnly transaction.
            persons.save(person("Temporary")); assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            status.setRollbackOnly();
        });
        emf.getCache().evictAll(); assertEquals("Original", groupService.findById(g.getId()).getName());
        assertTrue(persons.findAll().isEmpty());
        tx.executeWithoutResult(status -> {
            groupService.findById(g.getId()); // readOnly REQUIRED joins the outer read-write transaction.
            assertFalse(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
        });
    }

    @Test void importsGroupsAndNestedObjectsWithPrivateHistory() {
        var imports = context.getBean(ImportService.class);
        var success = imports.run("user1", file(tomlRow("First") + personToml() + tomlRow("Second"))).result();
        assertEquals(ImportOperation.Status.SUCCESS, success.status());
        assertEquals(2, success.addedCount());
        assertEquals(2, groups.count());
        assertEquals(1, persons.count());
        assertEquals(1, count("Location"));
        assertEquals(2, count("Coordinates"));
        assertEquals(1, imports.list("user1", false, 0).total());
        assertEquals(0, imports.list("user2", false, 0).total());
        assertEquals(1, imports.list("admin", true, 0).total());
        assertThrows(EntityNotFoundException.class, () -> imports.find(success.id(), "user2", false));
        assertEquals(success.id(), imports.find(success.id(), "admin", true).id());
    }

    @Test void lateDatabaseFailureRollsBackGroupPersonAndLocationButKeepsHistory() throws SQLException {
        var imports = context.getBean(ImportService.class);
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE study_group ADD CONSTRAINT lab2_test_name CHECK (name <> 'Rejected')");
        }
        try {
            var failed = imports.run("user1", file(tomlRow("Saved first") + personToml() + tomlRow("Rejected"))).result();
            assertEquals(ImportOperation.Status.FAILED, failed.status());
            assertNull(failed.addedCount());
            assertTrue(failed.detail().contains("Запись 2"), failed.detail());
            assertEquals(0, groups.count());
            assertEquals(0, persons.count());
            assertEquals(0, count("Location"));
            assertEquals(0, count("Coordinates"));
            assertEquals(1, imports.list("user1", false, 0).total());
        } finally {
            try (Connection connection = connection(); Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE study_group DROP CONSTRAINT lab2_test_name");
            }
        }
    }

    @Test void rejectsMalformedUnknownAndDuplicateImportRows() {
        var imports = context.getBean(ImportService.class);
        for (String contents : List.of(
                "[[groups]]\nname =", tomlRow("One").replace("name =", "unexpected ="),
                tomlRow("Same  Name") + tomlRow(" same name "),
                tomlRow("Zero").replace("averageMark = 4", "averageMark = 0"))) {
            var failed = imports.run("user1", file(contents)).result();
            assertEquals(ImportOperation.Status.FAILED, failed.status(), failed.detail());
            assertNull(failed.addedCount());
        }
        assertEquals(0, groups.count());
        assertEquals(4, imports.list("user1", false, 0).total());
    }

    @Test void rejectsTomlCoercionAndRecordsInvalidDiagnostic() {
        var imports = context.getBean(ImportService.class);
        String row = tomlRow("Strict");
        for (String invalid : List.of(
                row.replace("semesterEnum = \"SECOND\"", "semesterEnum = 2"),
                row.replace("name = \"Strict\"", "name = 123"),
                row + "studentsCount = \"25\"\n",
                row + "groupAdminId = \"\"\n",
                row + "groupAdminId = \"\"\n" + personToml(),
                row + personToml().replace("hairColor = \"BLACK\"", "hairColor = 1"),
                row.replace("Strict", "\u00a0"),
                row + personToml().replace("Nested", "\u00a0"),
                row + "\"bad\\u0000key\" = 1\n")) {
            var failed = imports.run("user1", file(invalid)).result();
            assertEquals(ImportOperation.Status.FAILED, failed.status(), invalid);
            assertNull(failed.addedCount());
            assertNotNull(failed.detail());
        }
        assertEquals(0, groups.count());
        assertEquals(0, persons.count());
    }

    @Test void preservesLongValuesAcrossTomlAndJson() {
        var imports = context.getBean(ImportService.class);
        String row = tomlRow("Large").replace("x = 1", "x = -9223372036854775808")
                + "studentsCount = 9223372036854775807\n";
        assertEquals(ImportOperation.Status.SUCCESS, imports.run("user1", file(row)).result().status());
        var group = groups.findAll().get(0);
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        var json = mapper.readTree(mapper.writeValueAsString(group));
        assertEquals("9223372036854775807", json.path("studentsCount").textValue());
        assertEquals("-9223372036854775808", json.path("coordinates").path("x").textValue());
        var submitted = mapper.treeToValue(json, StudyGroup.class);
        assertEquals(Long.MAX_VALUE, submitted.getStudentsCount());
        assertEquals(Long.MIN_VALUE, submitted.getCoordinates().getX());
    }

    @Test void serializesCompetingCreatesAndImportVersusCrud() throws Exception {
        var competing = race(() -> tryCreate(group("  Same Name ", 10L, null)),
                () -> tryCreate(group("same  name", 10L, null)));
        assertEquals(1, competing.stream().filter(Boolean::booleanValue).count());
        var imports = context.getBean(ImportService.class);
        var mixed = race(() -> tryCreate(group("mixed", 10L, null)),
                () -> imports.run("user1", file(tomlRow("Mixed"))).result().status() == ImportOperation.Status.SUCCESS);
        assertEquals(1, mixed.stream().filter(Boolean::booleanValue).count());
        assertEquals(2, groups.count());
    }

    @Test void enforcesCampusAndAdvisorExceptionsAndValidatesEdit() {
        var fullTime = group("Shared", 10L, null);
        saveGroup(fullTime);
        var otherCampus = group("Shared", 10L, null);
        otherCampus.setCampusCode("NEVA");
        otherCampus = saveGroup(otherCampus);
        otherCampus.setCampusCode("KRON");
        var edited = otherCampus;
        assertThrows(GroupRules.GroupConflict.class, () -> updateGroup(edited));

        var distant = group("Shared", 10L, null);
        distant.setFormOfEducation(FormOfEducation.DISTANCE_EDUCATION);
        saveGroup(distant);
        var distantDuplicate = group("Shared", 10L, null);
        distantDuplicate.setFormOfEducation(FormOfEducation.DISTANCE_EDUCATION);
        distantDuplicate.setCampusCode("NEVA");
        assertThrows(GroupRules.GroupConflict.class, () -> saveGroup(distantDuplicate));

        Person advisor = personService.save(person("Advisor"));
        var graduation = group("Graduation", 10L, advisor);
        graduation.setSemesterEnum(Semester.EIGHTH);
        saveGroup(graduation);
        var competing = group("Other", 10L, advisor);
        competing.setSemesterEnum(Semester.EIGHTH);
        assertThrows(GroupRules.GroupConflict.class, () -> saveGroup(competing));
        competing.setFormOfEducation(FormOfEducation.EVENING_CLASSES);
        saveGroup(competing);
    }

    @Test void checksVersionOnConcurrentEditAndDeleteAndOnCoordinatesOnly() throws Exception {
        long id = saveGroup(group("Versioned", 10L, null)).getId();
        StudyGroup edit = groupService.findById(id);
        long oldVersion = edit.getVersion();
        edit.getCoordinates().setX(99L);
        updateGroup(edit);
        assertEquals(99L, groupService.findById(id).getCoordinates().getX());
        assertNotEquals(oldVersion, groupService.findById(id).getVersion());

        var left = groupService.findById(id);
        var right = groupService.findById(id);
        left.setName("Left edit");
        right.setName("Right edit");
        assertEquals(1, race(() -> tryUpdate(left), () -> tryUpdate(right))
                .stream().filter(Boolean::booleanValue).count());

        var update = groupService.findById(id);
        long version = update.getVersion();
        update.setName("Final edit");
        var result = race(() -> tryUpdate(update), () -> {
            try {
                groupService.delete(id, version);
                return true;
            } catch (GroupRules.GroupConflict | EntityNotFoundException expected) {
                return false;
            }
        });
        assertEquals(1, result.stream().filter(Boolean::booleanValue).count());
        if (result.get(0)) assertEquals("Final edit", groupService.findById(id).getName());
        else assertTrue(groups.findById(id).isEmpty());
    }

    @Test void comparesIsolationLevelsForCheckThenInsertWithoutInterlock() throws Exception {
        executeSql("create table lab2_isolation_probe (label varchar(20))");
        try {
            for (int level : List.of(Connection.TRANSACTION_READ_COMMITTED,
                    Connection.TRANSACTION_REPEATABLE_READ, Connection.TRANSACTION_SERIALIZABLE)) {
                executeSql("truncate lab2_isolation_probe");
                var afterRead = new CyclicBarrier(2);
                var outcome = race(() -> checkThenInsert(level, afterRead), () -> checkThenInsert(level, afterRead));
                assertEquals(level == Connection.TRANSACTION_SERIALIZABLE ? 1 : 2,
                        outcome.stream().filter(Boolean::booleanValue).count());
            }
            try (Connection connection = connection(); Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("show transaction_isolation")) {
                assertTrue(result.next());
                assertEquals("read committed", result.getString(1));
            }
        } finally {
            executeSql("drop table lab2_isolation_probe");
        }
    }

    private boolean checkThenInsert(int level, CyclicBarrier afterRead) throws Exception {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            connection.setTransactionIsolation(level);
            connection.setAutoCommit(false);
            try {
                try (ResultSet result = statement.executeQuery("select count(*) from lab2_isolation_probe where label='same'")) {
                    assertTrue(result.next());
                    assertEquals(0, result.getInt(1));
                }
                afterRead.await(8, TimeUnit.SECONDS);
                statement.executeUpdate("insert into lab2_isolation_probe values ('same')");
                connection.commit();
                return true;
            } catch (SQLException error) {
                connection.rollback();
                if ("40001".equals(error.getSQLState())) return false;
                throw error;
            }
        }
    }

    private void executeSql(String sql) throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private StudyGroup saveGroup(StudyGroup group) {
        return groupService.save(group, advisorId(group));
    }

    private StudyGroup updateGroup(StudyGroup group) {
        return groupService.update(group.getId(), group.getVersion(), group, advisorId(group));
    }

    private Long advisorId(StudyGroup group) {
        return group.getGroupAdmin() == null ? null : group.getGroupAdmin().getId();
    }

    private boolean tryCreate(StudyGroup group) {
        try {
            saveGroup(group);
            return true;
        } catch (GroupRules.GroupConflict expected) {
            return false;
        }
    }

    private boolean tryUpdate(StudyGroup group) {
        try {
            updateGroup(group);
            return true;
        } catch (GroupRules.GroupConflict | EntityNotFoundException expected) {
            return false;
        }
    }

    private <T> List<T> race(Callable<T> first, Callable<T> second) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            Future<T> left = pool.submit(() -> { start.await(5, TimeUnit.SECONDS); return first.call(); });
            Future<T> right = pool.submit(() -> { start.await(5, TimeUnit.SECONDS); return second.call(); });
            return List.of(left.get(20, TimeUnit.SECONDS), right.get(20, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    private long count(String entity) {
        return tx.execute(status -> em().createQuery("select count(e) from " + entity + " e", Long.class).getSingleResult());
    }

    private MockMultipartFile file(String contents) {
        return new MockMultipartFile("file", "groups.toml", "application/toml", contents.getBytes(StandardCharsets.UTF_8));
    }

    private String tomlRow(String name) {
        return """
                [[groups]]
                name = "%s"
                admissionYear = 2026
                campusCode = "KRON"
                formOfEducation = "FULL_TIME_EDUCATION"
                semesterEnum = "SECOND"
                expelledStudents = 1
                shouldBeExpelled = 1
                averageMark = 4
                coordinates = { x = 1, y = 2 }
                """.formatted(name);
    }

    private String personToml() {
        return """
                [groups.groupAdmin]
                name = "Nested"
                birthday = "2001-01-01"
                hairColor = "BLACK"
                location = { x = 1.5, y = 2, name = "Campus" }
                """;
    }

    static EntityManager em() { return Objects.requireNonNull(EntityManagerFactoryUtils.getTransactionalEntityManager(emf)); }
}
