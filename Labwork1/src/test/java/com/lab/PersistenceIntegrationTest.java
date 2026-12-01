package com.lab;

import com.lab.config.JpaConfig;
import com.lab.controller.PersonController;
import com.lab.controller.StudyGroupController;
import com.lab.model.*;
import com.lab.repository.*;
import com.lab.service.*;
import jakarta.persistence.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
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
@EnabledIfEnvironmentVariable(named = "LAB1_INTEGRATION_TESTS", matches = "true")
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
            s.execute("TRUNCATE study_group, person, coordinates, location RESTART IDENTITY CASCADE");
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
        g.setSemesterEnum(Semester.SECOND); g.setGroupAdmin(admin);
        Coordinates c = new Coordinates(); c.setX(3L); c.setY(4L); g.setCoordinates(c);
        return g;
    }

    @Test void personCrudPreservesNationalityComparisonAndOrphanRemoval() {
        Person p = personService.save(person("Alpha"));
        assertTrue(p.getId() > 0); assertEquals(Country.ITALY, personService.findById(p.getId()).getNationality());
        Long oldLocation = p.getLocation().getId();
        p.setNationality(Country.CHINA); p.setLocation(null);
        Person updated = personService.update(p);
        assertEquals(Country.CHINA, personService.findById(updated.getId()).getNationality());
        assertTrue(updated.compareTo(person("Beta")) < 0);
        assertEquals(0L, tx.execute(s -> em().createQuery("select count(l) from Location l where l.id = :id", Long.class).setParameter("id", oldLocation).getSingleResult()).longValue());
        personService.delete(p.getId()); assertTrue(persons.findById(p.getId()).isEmpty());
    }

    @Test void generatedIdsLifecycleAndCascadesWork() {
        StudyGroup g = groupService.save(group("Alpha", 10L, null));
        assertTrue(g.getId() > 0); assertNotNull(g.getCreationDate()); assertTrue(g.getCoordinates().getId() > 0);
        var created = g.getCreationDate(); Long coordinateId = g.getCoordinates().getId();
        g.setName("Changed"); g.setCreationDate(created.plusDays(1)); groupService.update(g);
        emf.getCache().evictAll(); assertTrue(Math.abs(java.time.Duration.between(created, groupService.findById(g.getId()).getCreationDate()).toNanos()) < 1000);
        groupService.delete(g.getId());
        assertEquals(0L, tx.execute(s -> em().createQuery("select count(c) from Coordinates c where c.id=:id", Long.class).setParameter("id", coordinateId).getSingleResult()).longValue());
    }

    @Test void specificationFiltersCountPagingAndNullableAdminSortingAgree() {
        Person admin = personService.save(person("Admin"));
        groupService.save(group("Alpha", 10L, admin)); groupService.save(group("Alphabet", 20L, null));
        Map<String,Object> filter = Map.of("name", "Alpha");
        assertEquals(1, groupService.findAll(filter, 1, 10, "id", true).getNumberOfElements());
        assertEquals(1, groupService.findAll(filter, 1, 10, "id", true).getTotalElements());
        assertEquals(1, groupService.findAll(Map.of("groupAdmin.name", "Admin"), 1, 10, "id", true).getTotalElements());
        assertEquals(2, groupService.findAll(Map.of(), 1, 10, "groupAdmin.name", true).getNumberOfElements());
        assertEquals("Alphabet", groupService.findAll(Map.of(), 2, 1, "id", true).getContent().get(0).getName());
        assertEquals(2, groupService.findAll(Map.of("semesterEnum", "SECOND"), 1, 1, "id", true).getTotalElements());
        assertEquals(0, groupService.findAll(Map.of("name", "Al"), 1, 10, "id", true).getTotalElements());
        assertEquals(2, groupService.findAll(Map.of("formOfEducation", "FULL_TIME_EDUCATION"), 1, 10, "id", true).getTotalElements());
        var beyondLast = groupService.findAll(Map.of(), 3, 1, "id", true);
        assertTrue(beyondLast.isEmpty());
        assertEquals(2, beyondLast.getTotalElements());
        assertThrows(IllegalArgumentException.class, () -> groupService.findAll(Map.of("semesterEnum", "BAD"), 1, 10, "id", true));
    }

    @Test void serviceOperationsAndLinkedPersonDeletionRespectRules() {
        Person a = personService.save(person("Alpha")); Person b = personService.save(person("Beta"));
        StudyGroup source = groupService.save(group("Source", 10L, a));
        StudyGroup target = groupService.save(group("Target", 5L, b));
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
        StudyGroup source = groupService.save(group("Source", 10L, null));
        StudyGroup target = groupService.save(group("Target", 5L, null));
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
        Person admin = people.create(person("Original"));
        StudyGroup original = collection.create(group("Original", 2L, admin));

        Person submitted = person("Replacement");
        submitted.setId(admin.getId());
        assertThrows(IllegalArgumentException.class, () -> people.create(submitted));
        submitted.setId(null);
        submitted.getLocation().setId(admin.getLocation().getId());
        assertThrows(IllegalArgumentException.class, () -> people.create(submitted));

        StudyGroup duplicate = group("Replacement", 1L, null);
        duplicate.setId(original.getId());
        assertThrows(IllegalArgumentException.class, () -> collection.create(duplicate));
        duplicate.setId(null);
        duplicate.getCoordinates().setId(original.getCoordinates().getId());
        assertThrows(IllegalArgumentException.class, () -> collection.create(duplicate));
        duplicate.getCoordinates().setId(null);
        duplicate.setCreationDate(original.getCreationDate());
        assertThrows(IllegalArgumentException.class, () -> collection.create(duplicate));

        assertEquals(1L, persons.count());
        assertEquals(1L, groups.count());
        assertEquals("Original", groupService.findById(original.getId()).getName());
        assertEquals(admin.getId(), original.getGroupAdmin().getId());
    }

    @Test void simultaneousTransfersPreserveBothContributions() throws Exception {
        long left = groupService.save(group("Left", 3L, null)).getId();
        long right = groupService.save(group("Right", 7L, null)).getId();
        long target = groupService.save(group("Target", 2L, null)).getId();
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
        StudyGroup g = groupService.save(group("Valid", 10L, null));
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
        StudyGroup g = groupService.save(group("Original", 10L, null));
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

    static EntityManager em() { return Objects.requireNonNull(EntityManagerFactoryUtils.getTransactionalEntityManager(emf)); }
}
