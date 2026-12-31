package de.guc.services;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.hibernate.envers.AuditReader;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.DefaultRevisionEntity;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;

import de.guc.entities.EntryOrCancellation;
import de.guc.entities.MemberEntity;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.RequestScoped;
import jakarta.persistence.EntityManager;

@RequestScoped
public class HistoryServiceImpl implements HistoryService {

    private static record EnversResult<T>(T entity, DefaultRevisionEntity revision, RevisionType revType){
        public static <T> EnversResult<T> fromEnvers(Object result, Class<T> cls) {
            final Object[] a = (Object[]) result;
            return new EnversResult<T>((T) a[0], (DefaultRevisionEntity) a[1], (RevisionType) a[2]);
        }
    }

    private static EnversResult<MemberEntity> toResult(Object o) {
        return EnversResult.fromEnvers(o, MemberEntity.class);
    }
    
    private final EntityManager entityManager; 

    public HistoryServiceImpl(EntityManager em) {
        this.entityManager = Objects.requireNonNull(em);
    }
    
    public Collection<StateChange> stateChanges() {
        Log.debug("searching state-changes");
        // Flush pending changes so Envers audit records are created before querying
        this.entityManager.flush();
        final AuditReader ar = AuditReaderFactory.get(this.entityManager);
        // Fetch ALL revisions — hasChanged() only returns the "new" side,
        // but we need both old and new revisions to compute the change.
        final var resultList = (List<Object>) ar.createQuery()
            .forRevisionsOfEntity(MemberEntity.class, false, true)
            .getResultList();
        Log.info(String.format("found %d change entries", resultList.size()));
        return processStateChanges(resultList);
    }

    /**
     * Process raw Envers audit results into StateChange objects.
     * Extracted for testability — can be called directly with mock audit data.
     *
     * @param resultList list of Object[]{entity, revision, revisionType}
     * @return collection of detected state changes
     */
    public Collection<StateChange> processStateChanges(List<Object> resultList) {
       final var convertedResult = resultList.stream()
           .map(HistoryServiceImpl::toResult)
           .toList();

        final var changesPerUser = convertedResult.stream().collect(Collectors.groupingBy(er -> er.entity.id));
        List<StateChange> result = new ArrayList<>();
        for (var entry : changesPerUser.entrySet()) {
            final var value = entry.getValue();
            if (value.size() > 1) {
                value.sort(HistoryServiceImpl::compareAuditResults);
                for (int i = value.size() - 1; i > 0; i--) {
                    final var newEntity = value.get(i).entity();
                    final var oldEntity = value.get(i - 1).entity();
                    // Only create a StateChange if the state actually changed
                    if (!Objects.equals(oldEntity.state, newEntity.state)) {
                        final long changedAt = value.get(i).revision().getTimestamp();
                        final StateChange change = new StateChange(newEntity.id,
                                                                   newEntity.givenName,
                                                                   newEntity.name,
                                                                   oldEntity.state,
                                                                   newEntity.state,
                                                                   newEntity.stateEffective,
                                                                   LocalDateTime.ofInstant(Instant.ofEpochMilli(changedAt), ZoneOffset.UTC) );
                        result.add(change);
                    }
                }
            }
        }
        Log.info(String.format("returning %d state changes", result.size()));
        return result;
    }

    public List<EntryOrCancellation> cancellations(LocalDate after) {
        Log.infof("Querying cancellations after %tF", after);
        // Flush pending changes so Envers audit records are created before querying
        this.entityManager.flush();
        final AuditReader ar = AuditReaderFactory.get(this.entityManager);
        final long epochSecond = after.atStartOfDay(ZoneId.systemDefault()).toEpochSecond();
	final var list = (List<Object[]>) ar.createQuery().forRevisionsOfEntityWithChanges(MemberEntity.class, false)
            .add(AuditEntity.property("exitDate").isNotNull())
            .add(AuditEntity.revisionProperty("timestamp").ge(epochSecond * 1000))
            .addOrder(AuditEntity.revisionNumber().asc())
            .getResultList();

        Log.infof("Found %d cancellations since %tF", list.size(), after);
        return processCancellations(list);
    }

    /**
     * Process raw Envers audit results into EntryOrCancellation objects.
     * Extracted for testability — can be called directly with mock audit data.
     *
     * @param list list of Object[]{entity, revision, revisionType, changeSet}
     * @return list of cancellations
     */
    public List<EntryOrCancellation> processCancellations(List<Object[]> list) {
        return list.stream()
            .map(HistoryServiceImpl::toResult)
            .map(er -> new EntryOrCancellation(er.entity().givenName,
                er.entity().name,
                er.entity().exitDate))
                .toList();
    }

    private static int compareAuditResults(EnversResult<MemberEntity> a, EnversResult<MemberEntity> b) {
        final long timestampA = a.revision().getTimestamp();
        final long timestampB = b.revision().getTimestamp();
        return Long.compare(timestampA, timestampB);
    }
}
