package de.guc.service;

import de.guc.services.HistoryService;
import de.guc.services.HistoryServiceImpl;
import de.guc.entities.MemberEntity;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.hibernate.envers.DefaultRevisionEntity;
import org.hibernate.envers.RevisionType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for HistoryServiceImpl
 *
 * These tests call the extracted processing methods (processStateChanges,
 * processCancellations) directly with mock Envers audit data, avoiding the
 * need for a real Envers/H2 integration which has known issues with UPDATE
 * audit record creation.
 */
@QuarkusTest
public class HistoryServiceImplTest {

    @Inject
    HistoryServiceImpl historyServiceImpl;

    // ========== Helpers to create mock audit data ==========

    private MemberEntity createMember(UUID id, String name, String givenName, String state, LocalDate stateEffective, LocalDate exitDate) {
        MemberEntity m = new MemberEntity();
        m.id = id;
        m.name = name;
        m.givenName = givenName;
        m.state = state;
        m.stateEffective = stateEffective;
        m.exitDate = exitDate;
        m.entryDate = LocalDate.of(2020, 1, 15);
        m.dayOfBirth = LocalDate.of(1990, 5, 20);
        m.gender = "male";
        m.dfvNumber = 12345;
        m.dse = true;
        m.rabatt = false;
        m.street = "Main Street";
        m.zipCode = "12345";
        m.city = "Berlin";
        m.mobile = "+123456789";
        m.email = "test@example.com";
        m.emailList = true;
        return m;
    }

    private DefaultRevisionEntity createRevision(long timestamp) {
        DefaultRevisionEntity rev = new DefaultRevisionEntity();
        rev.setTimestamp(timestamp);
        return rev;
    }

    /** Returns an Object (containing Object[]) for processStateChanges(List<Object>). */
    private Object auditRow(MemberEntity entity, DefaultRevisionEntity revision, RevisionType type) {
        return new Object[]{entity, revision, type};
    }

    // ========== processStateChanges Tests ==========

    @Test
    public void testProcessStateChanges_EmptyList() {
        Collection<HistoryService.StateChange> result = historyServiceImpl.processStateChanges(new ArrayList<>());
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    public void testProcessStateChanges_SingleRevisionNoChange() {
        UUID memberId = UUID.randomUUID();
        MemberEntity member = createMember(memberId, "Doe", "John", "aktiv", LocalDate.of(2020, 1, 15), null);
        DefaultRevisionEntity rev = createRevision(1000L);

        List<Object> auditData = List.of(auditRow(member, rev, RevisionType.ADD));

        Collection<HistoryService.StateChange> result = historyServiceImpl.processStateChanges(auditData);
        assertNotNull(result);
        assertTrue(result.isEmpty(), "Single revision should produce no state changes");
    }

    @Test
    public void testProcessStateChanges_StateChanged() {
        UUID memberId = UUID.randomUUID();
        long ts1 = 1000L;
        long ts2 = 2000L;

        MemberEntity oldEntity = createMember(memberId, "Doe", "John", "aktiv", LocalDate.of(2020, 1, 15), null);
        DefaultRevisionEntity rev1 = createRevision(ts1);

        MemberEntity newEntity = createMember(memberId, "Doe", "John", "passiv", LocalDate.now(), null);
        DefaultRevisionEntity rev2 = createRevision(ts2);

        List<Object> auditData = List.of(
            auditRow(oldEntity, rev1, RevisionType.ADD),
            auditRow(newEntity, rev2, RevisionType.MOD)
        );

        Collection<HistoryService.StateChange> result = historyServiceImpl.processStateChanges(auditData);

        assertNotNull(result);
        assertEquals(1, result.size(), "Expected exactly one state change");

        HistoryService.StateChange change = result.iterator().next();
        assertEquals(memberId, change.id());
        assertEquals("aktiv", change.oldState());
        assertEquals("passiv", change.newState());
        assertEquals("Doe", change.name());
        assertEquals("John", change.givenName());
        assertNotNull(change.changedAt());
    }

    @Test
    public void testProcessStateChanges_StateUnchanged() {
        UUID memberId = UUID.randomUUID();

        MemberEntity entity1 = createMember(memberId, "Doe", "John", "aktiv", LocalDate.of(2020, 1, 15), null);
        MemberEntity entity2 = createMember(memberId, "Doe", "John", "aktiv", LocalDate.of(2020, 1, 15), null);

        List<Object> auditData = List.of(
            auditRow(entity1, createRevision(1000L), RevisionType.ADD),
            auditRow(entity2, createRevision(2000L), RevisionType.MOD)
        );

        Collection<HistoryService.StateChange> result = historyServiceImpl.processStateChanges(auditData);
        assertNotNull(result);
        assertTrue(result.isEmpty(), "Unchanged state should produce no state changes");
    }

    @Test
    public void testProcessStateChanges_MultipleChanges() {
        UUID memberId = UUID.randomUUID();

        MemberEntity e1 = createMember(memberId, "Doe", "John", "aktiv", LocalDate.of(2020, 1, 15), null);
        MemberEntity e2 = createMember(memberId, "Doe", "John", "passiv", LocalDate.now().minusDays(10), null);
        MemberEntity e3 = createMember(memberId, "Doe", "John", "berufst\u00e4tig", LocalDate.now(), null);

        List<Object> auditData = List.of(
            auditRow(e1, createRevision(1000L), RevisionType.ADD),
            auditRow(e2, createRevision(2000L), RevisionType.MOD),
            auditRow(e3, createRevision(3000L), RevisionType.MOD)
        );

        Collection<HistoryService.StateChange> result = historyServiceImpl.processStateChanges(auditData);

        assertNotNull(result);
        assertEquals(2, result.size(), "Expected 2 state changes for 3 revisions");
    }

    @Test
    public void testProcessStateChanges_MultipleMembers() {
        UUID member1Id = UUID.randomUUID();
        UUID member2Id = UUID.randomUUID();

        MemberEntity m1_old = createMember(member1Id, "Doe", "John", "aktiv", LocalDate.of(2020, 1, 15), null);
        MemberEntity m1_new = createMember(member1Id, "Doe", "John", "passiv", LocalDate.now(), null);
        MemberEntity m2_old = createMember(member2Id, "Smith", "Jane", "aktiv", LocalDate.of(2020, 2, 20), null);
        MemberEntity m2_new = createMember(member2Id, "Smith", "Jane", "berufst\u00e4tig", LocalDate.now(), null);

        List<Object> auditData = List.of(
            auditRow(m1_old, createRevision(1000L), RevisionType.ADD),
            auditRow(m1_new, createRevision(2000L), RevisionType.MOD),
            auditRow(m2_old, createRevision(1500L), RevisionType.ADD),
            auditRow(m2_new, createRevision(2500L), RevisionType.MOD)
        );

        Collection<HistoryService.StateChange> result = historyServiceImpl.processStateChanges(auditData);

        assertNotNull(result);
        assertEquals(2, result.size(), "Expected one state change per member");

        boolean hasMember1 = result.stream().anyMatch(sc -> member1Id.equals(sc.id()));
        boolean hasMember2 = result.stream().anyMatch(sc -> member2Id.equals(sc.id()));
        assertTrue(hasMember1, "Expected state change for member 1");
        assertTrue(hasMember2, "Expected state change for member 2");
    }

    // ========== processCancellations Tests ==========

    @Test
    public void testProcessCancellations_EmptyList() {
        List<de.guc.entities.EntryOrCancellation> result = historyServiceImpl.processCancellations(new ArrayList<>());
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    public void testProcessCancellations_WithExitDate() {
        UUID memberId = UUID.randomUUID();
        LocalDate exitDate = LocalDate.now().minusDays(1);

        MemberEntity member = createMember(memberId, "Doe", "John", "passiv", LocalDate.now(), exitDate);
        DefaultRevisionEntity rev = createRevision(1000L);

        List<Object[]> auditData = new ArrayList<>();
        auditData.add(new Object[]{member, rev, RevisionType.MOD, java.util.Set.of("exitDate")});

        List<de.guc.entities.EntryOrCancellation> result = historyServiceImpl.processCancellations(auditData);

        assertNotNull(result);
        assertEquals(1, result.size());

        de.guc.entities.EntryOrCancellation entry = result.get(0);
        assertEquals("Doe", entry.name());
        assertEquals("John", entry.givenName());
        assertEquals(exitDate, entry.date());
    }

    @Test
    public void testProcessCancellations_MultipleMembers() {
        UUID member1Id = UUID.randomUUID();
        UUID member2Id = UUID.randomUUID();
        LocalDate exitDate1 = LocalDate.now().minusDays(1);
        LocalDate exitDate2 = LocalDate.now().minusDays(5);

        MemberEntity m1 = createMember(member1Id, "Doe", "John", "passiv", LocalDate.now(), exitDate1);
        MemberEntity m2 = createMember(member2Id, "Smith", "Jane", "passiv", LocalDate.now(), exitDate2);

        List<Object[]> auditData = new ArrayList<>();
        auditData.add(new Object[]{m1, createRevision(1000L), RevisionType.MOD, java.util.Set.of("exitDate")});
        auditData.add(new Object[]{m2, createRevision(2000L), RevisionType.MOD, java.util.Set.of("exitDate")});

        List<de.guc.entities.EntryOrCancellation> result = historyServiceImpl.processCancellations(auditData);

        assertNotNull(result);
        assertEquals(2, result.size());
    }
}
