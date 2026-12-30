package at.repository;

import at.dtos.Collection.CollectionDTO;
import at.dtos.Example.ExampleOverviewDTO;
import at.dtos.Folder.FolderDTO;
import at.dtos.Notification.CollectionInviteDTO;
import at.dtos.Test.TestOverviewDTO;
import at.enums.NotificationActionType;
import at.enums.NotificationType;
import at.enums.InviteStatus;
import at.enums.InviteType;
import at.enums.SubscriptionModel;
import at.model.*;
import at.model.helper.AppTime;
import at.model.helper.Focus;
import at.service.MediaStorageService;
import at.service.SubscriptionLimitService;
import at.websocket.CollectionSocket;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.Response;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jboss.logging.Logger;

@ApplicationScoped
@Transactional
public class CollectionRepository {
    private static final Logger LOG = Logger.getLogger(CollectionRepository.class);
    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final long MAX_PROFILE_IMAGE_SIZE = 2L * 1024L * 1024L;

    @Inject
    EntityManager em;

    @Inject
    NotificationRepository notificationRepository;

    @Inject
    MediaStorageService mediaStorageService;

    @Inject
    SubscriptionLimitService subscriptionLimitService;

    public Response getYourCollections(UUID userId) {
        /*
         * One collection query plus a fixed number of batch queries.
         * This replaces the previous per-collection Example/Test/Folder queries
         * and avoids the N+1 behaviour as the number of collections grows.
         */
        List<Collection> collections = em.createQuery(
                        """
                        SELECT DISTINCT c
                        FROM Collection c
                        LEFT JOIN FETCH c.admin
                        LEFT JOIN c.users member
                        WHERE c.admin.id = :userId
                           OR member.id = :userId
                        ORDER BY c.name
                        """, Collection.class)
                .setParameter("userId", userId)
                .getResultList();

        if (collections.isEmpty()) {
            return Response.ok(List.of()).build();
        }

        List<UUID> collectionIds = collections.stream()
                .map(Collection::getId)
                .toList();

        /*
         * Initialize users and focus lists in two batch queries instead of
         * triggering lazy-load queries once per collection while mapping DTOs.
         * They are intentionally fetched separately to avoid multiple-bag fetches.
         */
        em.createQuery(
                        """
                        SELECT DISTINCT c
                        FROM Collection c
                        LEFT JOIN FETCH c.users
                        WHERE c.id IN :collectionIds
                        """, Collection.class)
                .setParameter("collectionIds", collectionIds)
                .getResultList();

        em.createQuery(
                        """
                        SELECT DISTINCT c
                        FROM Collection c
                        LEFT JOIN FETCH c.focusList
                        WHERE c.id IN :collectionIds
                        """, Collection.class)
                .setParameter("collectionIds", collectionIds)
                .getResultList();

        Map<UUID, List<ExampleOverviewDTO>> examplesByCollection =
                loadExampleOverviews(collectionIds);
        Map<UUID, List<TestOverviewDTO>> testsByCollection =
                loadTestOverviews(collectionIds);
        Map<UUID, List<FolderDTO>> foldersByCollection =
                loadFolderDtos(collectionIds);

        List<CollectionDTO> result = collections.stream()
                .map(collection -> toCollectionDTOWithCounts(
                        collection,
                        examplesByCollection.getOrDefault(collection.getId(), List.of()),
                        testsByCollection.getOrDefault(collection.getId(), List.of()),
                        foldersByCollection.getOrDefault(collection.getId(), List.of())
                ))
                .toList();

        return Response.ok(result).build();
    }

    private Map<UUID, List<ExampleOverviewDTO>> loadExampleOverviews(List<UUID> collectionIds) {
        List<Example> examples = em.createQuery(
                        """
                        SELECT DISTINCT e
                        FROM Example e
                        LEFT JOIN FETCH e.focusList
                        LEFT JOIN FETCH e.admin
                        LEFT JOIN FETCH e.folder
                        WHERE e.collection.id IN :collectionIds
                        ORDER BY e.collection.id, e.createdAt DESC
                        """,
                        Example.class
                )
                .setParameter("collectionIds", collectionIds)
                .getResultList();

        return examples.stream()
                .collect(Collectors.groupingBy(
                        e -> e.getCollection().getId(),
                        LinkedHashMap::new,
                        Collectors.mapping(
                                e -> new ExampleOverviewDTO(
                                        e.getId(),
                                        e.getType(),
                                        e.getInstruction(),
                                        e.getQuestion(),
                                        e.getAdmin() != null ? e.getAdmin().getUsername() : null,
                                        e.getAdmin() != null ? e.getAdmin().getId() : null,
                                        e.getFocusList() != null
                                                ? new java.util.LinkedList<>(e.getFocusList())
                                                : List.of(),
                                        e.getFolder() != null ? e.getFolder().getId() : null,
                                        e.getCreatedAt(),
                                        e.getUpdatedAt()
                                ),
                                Collectors.toList()
                        )
                ));
    }

    private Map<UUID, List<TestOverviewDTO>> loadTestOverviews(List<UUID> collectionIds) {
        List<Object[]> rows = em.createQuery(
                        """
                        SELECT t.collection.id,
                               new at.dtos.Test.TestOverviewDTO(
                                   t.id,
                                   t.name,
                                   SIZE(t.exampleList),
                                   t.duration,
                                   admin.username,
                                   admin.id,
                                   t.createdAt,
                                   t.updatedAt,
                                   folder.id
                               )
                        FROM Test t
                        LEFT JOIN t.admin admin
                        LEFT JOIN t.folder folder
                        WHERE t.collection.id IN :collectionIds
                        ORDER BY t.collection.id, t.createdAt DESC
                        """,
                        Object[].class
                )
                .setParameter("collectionIds", collectionIds)
                .getResultList();

        Map<UUID, List<TestOverviewDTO>> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            UUID collectionId = (UUID) row[0];
            TestOverviewDTO dto = (TestOverviewDTO) row[1];
            result.computeIfAbsent(collectionId, ignored -> new ArrayList<>()).add(dto);
        }

        return result;
    }

    private Map<UUID, List<FolderDTO>> loadFolderDtos(List<UUID> collectionIds) {
        List<Folder> folders = em.createQuery(
                        """
                        SELECT DISTINCT f
                        FROM Folder f
                        LEFT JOIN FETCH f.parent
                        WHERE f.collection.id IN :collectionIds
                        ORDER BY f.collection.id, f.createdAt DESC
                        """,
                        Folder.class
                )
                .setParameter("collectionIds", collectionIds)
                .getResultList();

        return folders.stream()
                .collect(Collectors.groupingBy(
                        f -> f.getCollection().getId(),
                        LinkedHashMap::new,
                        Collectors.mapping(
                                f -> new FolderDTO(
                                        f.getId(),
                                        f.getName(),
                                        f.getCollection().getId(),
                                        f.getParent() != null ? f.getParent().getId() : null,
                                        f.getCreatedAt(),
                                        f.getUpdatedAt()
                                ),
                                Collectors.toList()
                        )
                ));
    }

    private CollectionDTO toCollectionDTOWithCounts(
            Collection collection,
            List<ExampleOverviewDTO> examples,
            List<TestOverviewDTO> tests,
            List<FolderDTO> folders
    ) {
        return new CollectionDTO(
                collection.getId(),
                collection.getName(),
                collection.getLogoUrl(),
                collection.getAdminDTO(),
                examples,
                tests,
                folders,
                collection.getFocusList() != null
                        ? new java.util.LinkedList<>(collection.getFocusList())
                        : List.of(),
                collection.getUsers() != null
                        ? collection.getUsers().stream().map(User::toUserDTO).toList()
                        : List.of()
        );
    }

    public Response findById(UUID collectionId, UUID userId) {
        Collection collection = em.find(Collection.class, collectionId);
        if (collection == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }

        if ((!collection.getAdmin().getId().equals(userId)
                && collection.getUsers().stream().noneMatch(u -> u.getId().equals(userId)))) {
            return Response.status(Response.Status.FORBIDDEN).build();
        }

        return Response.ok(collection.toDTO()).build();
    }

    public Response addCollection(String collectionName, UUID userId) {
        User user = em.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);

        if (user == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("USER_NOT_FOUND")
                    .build();
        }

        em.refresh(user);
        Response collectionLimitError = validateCollectionCreationCapacity(user);
        if (collectionLimitError != null) {
            return collectionLimitError;
        }

        if (collectionName == null || collectionName.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("COLLECTION_NAME_EMPTY")
                    .build();
        }

        String cleanedName = collectionName.trim();

        Long existing = em.createQuery("""
            SELECT COUNT(c)
            FROM Collection c
            WHERE c.admin.id = :userId
              AND LOWER(c.name) = LOWER(:name)
            """, Long.class)
                .setParameter("userId", userId)
                .setParameter("name", cleanedName)
                .getSingleResult();

        if (existing > 0) {
            return Response.status(Response.Status.CONFLICT)
                    .entity("COLLECTION_NAME_EXISTS")
                    .build();
        }

        Collection collection = new Collection(cleanedName, user);
        em.persist(collection);
        em.flush();

        LOG.infof("event=collection.created userId=%s collectionId=%s", userId, collection.getId());
        return Response.ok(collection.toDTO()).build();
    }

    public Response deleteCollection(UUID collectionId, UUID userId) {
        Collection collection = em.find(Collection.class, collectionId);

        if (collection == null) {
            return Response.status(Response.Status.NOT_FOUND).entity("Collection not found").build();
        }

        if (!collection.getAdmin().getId().equals(userId)) {
            LOG.warnf("event=collection.delete.denied userId=%s collectionId=%s", userId, collectionId);
            return Response.status(Response.Status.FORBIDDEN).entity("Only the collection admin can delete the collection").build();
        }

        String logoUrl = collection.getLogoUrl();

        List<UUID> testIds = em.createQuery("""
            SELECT t.id
            FROM Test t
            WHERE t.collection.id = :collectionId
            """, UUID.class)
                .setParameter("collectionId", collectionId)
                .getResultList();

        List<UUID> exampleIds = em.createQuery("""
            SELECT e.id
            FROM Example e
            WHERE e.collection.id = :collectionId
            """, UUID.class)
                .setParameter("collectionId", collectionId)
                .getResultList();

        List<UUID> folderIds = collectFolderIds(collectionId);
        List<UUID> focusIds = em.createQuery("""
            SELECT f.id
            FROM Collection c JOIN c.focusList f
            WHERE c.id = :collectionId
            """, UUID.class)
                .setParameter("collectionId", collectionId)
                .getResultList();

        List<UUID> testExampleIds = collectTestExampleIds(testIds, exampleIds);
        deleteTestExamples(testExampleIds);
        deleteTestElementCollections(testIds);

        if (!testIds.isEmpty()) {
            em.createQuery("""
                DELETE FROM Test t
                WHERE t.id IN :testIds
                """)
                    .setParameter("testIds", testIds)
                    .executeUpdate();
        }

        if (!exampleIds.isEmpty()) {
            em.createQuery("""
                DELETE FROM Example e
                WHERE e.id IN :exampleIds
                """)
                    .setParameter("exampleIds", exampleIds)
                    .executeUpdate();
        }

        deleteFolders(folderIds);

        // clear invites of collection
        em.createQuery("DELETE FROM CollectionInvite i WHERE i.collection.id = :collectionId")
                .setParameter("collectionId", collectionId)
                .executeUpdate();

        // clear members and focus list join tables before deleting the collection itself
        collection.getUsers().clear();
        collection.getFocusList().clear();
        em.merge(collection);
        em.flush();

        if (!focusIds.isEmpty()) {
            em.createQuery("""
                DELETE FROM Focus f
                WHERE f.id IN :focusIds
                """)
                    .setParameter("focusIds", focusIds)
                    .executeUpdate();
        }

        if (logoUrl != null && !logoUrl.isBlank()) {
            mediaStorageService.delete(logoUrl);
        }

        em.remove(em.contains(collection) ? collection : em.merge(collection));
        em.flush();

        CollectionSocket.broadcast(collectionId);
        LOG.infof("event=collection.deleted userId=%s collectionId=%s tests=%d examples=%d folders=%d",
                userId, collectionId, testIds.size(), exampleIds.size(), folderIds.size());
        return Response.ok().build();
    }

    private List<UUID> collectFolderIds(UUID collectionId) {
        List<UUID> rootFolderIds = em.createQuery("""
            SELECT f.id
            FROM Folder f
            WHERE f.collection.id = :collectionId
              AND f.parent IS NULL
            """, UUID.class)
                .setParameter("collectionId", collectionId)
                .getResultList();

        Set<UUID> folderIds = new LinkedHashSet<>();
        for (UUID rootFolderId : rootFolderIds) {
            collectFolderIdsRecursive(rootFolderId, folderIds);
        }

        // Safety net for inconsistent data where a folder has a parent outside the current tree.
        folderIds.addAll(em.createQuery("""
            SELECT f.id
            FROM Folder f
            WHERE f.collection.id = :collectionId
            """, UUID.class)
                .setParameter("collectionId", collectionId)
                .getResultList());

        return new ArrayList<>(folderIds);
    }

    private void collectFolderIdsRecursive(UUID folderId, Set<UUID> folderIds) {
        if (!folderIds.add(folderId)) {
            return;
        }

        List<UUID> childFolderIds = em.createQuery("""
            SELECT f.id
            FROM Folder f
            WHERE f.parent.id = :folderId
            """, UUID.class)
                .setParameter("folderId", folderId)
                .getResultList();

        for (UUID childId : childFolderIds) {
            collectFolderIdsRecursive(childId, folderIds);
        }
    }

    private List<UUID> collectTestExampleIds(List<UUID> testIds, List<UUID> exampleIds) {
        Set<UUID> ids = new LinkedHashSet<>();

        if (testIds != null && !testIds.isEmpty()) {
            ids.addAll(em.createQuery("""
                SELECT te.id
                FROM TestExample te
                WHERE te.test.id IN :testIds
                """, UUID.class)
                    .setParameter("testIds", testIds)
                    .getResultList());
        }

        if (exampleIds != null && !exampleIds.isEmpty()) {
            ids.addAll(em.createQuery("""
                SELECT te.id
                FROM TestExample te
                WHERE te.example.id IN :exampleIds
                """, UUID.class)
                    .setParameter("exampleIds", exampleIds)
                    .getResultList());
        }

        return new ArrayList<>(ids);
    }

    private void deleteTestExamples(List<UUID> testExampleIds) {
        if (testExampleIds == null || testExampleIds.isEmpty()) {
            return;
        }

        em.createNativeQuery("""
            DELETE FROM test_example_variable_values
            WHERE test_example_id IN (:testExampleIds)
            """)
                .setParameter("testExampleIds", testExampleIds)
                .executeUpdate();

        em.createQuery("""
            DELETE FROM TestExample te
            WHERE te.id IN :testExampleIds
            """)
                .setParameter("testExampleIds", testExampleIds)
                .executeUpdate();
    }

    private void deleteTestElementCollections(List<UUID> testIds) {
        if (testIds == null || testIds.isEmpty()) {
            return;
        }

        em.createNativeQuery("DELETE FROM test_task_spacing WHERE test_id IN (:testIds)")
                .setParameter("testIds", testIds)
                .executeUpdate();

        em.createNativeQuery("DELETE FROM test_grading_levels WHERE test_id IN (:testIds)")
                .setParameter("testIds", testIds)
                .executeUpdate();

        em.createNativeQuery("DELETE FROM test_grade_percentages WHERE test_id IN (:testIds)")
                .setParameter("testIds", testIds)
                .executeUpdate();

        em.createNativeQuery("DELETE FROM test_manual_grade_minimums WHERE test_id IN (:testIds)")
                .setParameter("testIds", testIds)
                .executeUpdate();
    }

    private void deleteFolders(List<UUID> folderIds) {
        if (folderIds == null || folderIds.isEmpty()) {
            return;
        }

        List<UUID> reversedFolderIds = new ArrayList<>(folderIds);
        Collections.reverse(reversedFolderIds);

        for (UUID folderId : reversedFolderIds) {
            em.createQuery("""
                DELETE FROM Folder f
                WHERE f.id = :folderId
                """)
                    .setParameter("folderId", folderId)
                    .executeUpdate();
        }
    }

    public Response updateCollectionLogo(UUID collectionId, UUID userId, String logoUrl) {
        Collection collection = em.find(Collection.class, collectionId);

        if (collection == null) {
            return Response.status(Response.Status.NOT_FOUND).entity("Collection not found").build();
        }

        if (!collection.getAdmin().getId().equals(userId)) {
            return Response.status(Response.Status.FORBIDDEN).entity("Only the collection admin can update the logo").build();
        }

        collection.setLogoUrl(logoUrl);
        em.merge(collection);

        CollectionSocket.broadcast(collectionId);

        return Response.ok(collection.toDTO()).build();
    }

    public Response deleteCollectionLogo(UUID collectionId, UUID userId) {
        Collection collection = em.find(Collection.class, collectionId);

        if (collection == null) {
            return Response.status(Response.Status.NOT_FOUND).entity("Collection not found").build();
        }

        if (!collection.getAdmin().getId().equals(userId)) {
            return Response.status(Response.Status.FORBIDDEN).entity("Only the collection admin can delete the logo").build();
        }

        if (collection.getLogoUrl() == null || collection.getLogoUrl().isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Collection has no logo").build();
        }

        if(collection.getLogoUrl() != null && !collection.getLogoUrl().isBlank()) {
            mediaStorageService.delete(collection.getLogoUrl());
        }

        collection.setLogoUrl(null);
        em.merge(collection);

        CollectionSocket.broadcast(collectionId);

        return Response.ok(collection.toDTO()).build();
    }

    public Response leaveCollection(UUID collectionId, UUID userId) {
        Collection collection = em.find(Collection.class, collectionId);
        User user = em.find(User.class, userId);

        if (collection == null || user == null) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Collection or User not found").build();
        }

        if (collection.getAdmin().getId().equals(userId)) {
            return Response.status(Response.Status.BAD_REQUEST).entity("The admin cannot leave the collection").build();
        }

        if (!collection.getUsers().removeIf(u -> u.getId().equals(userId))) {
            return Response.status(Response.Status.BAD_REQUEST).entity("You are not a member of this collection").build();
        }

        em.merge(collection);

        CollectionSocket.broadcast(collectionId);

        LOG.infof("event=collection.left userId=%s collectionId=%s", userId, collectionId);
        return Response.ok().build();
    }

    public Response removeTeacher(UUID collectionId, UUID userId, UUID teacherId) {
        Collection collection = em.find(Collection.class, collectionId);
        User user = em.find(User.class, userId);
        User teacher = em.find(User.class, teacherId);

        if (collection == null || user == null || teacher == null) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Collection, User or Teacher not found").build();
        }

        if (!collection.getAdmin().getId().equals(userId)) {
            LOG.warnf("event=collection.teacher.remove.denied userId=%s collectionId=%s teacherId=%s",
                    userId, collectionId, teacherId);
            return Response.status(Response.Status.FORBIDDEN).entity("Only the collection admin can remove teachers").build();
        }

        if(!collection.getUsers().contains(teacher)){
            return Response.status(Response.Status.BAD_REQUEST).entity("This teacher is not a member of the collection").build();
        }

        collection.getUsers().remove(teacher);

        em.merge(collection);

        CollectionSocket.broadcast(collectionId);

        LOG.infof("event=collection.teacher.removed userId=%s collectionId=%s teacherId=%s",
                userId, collectionId, teacherId);
        return Response.ok().build();
    }

    private Response validateCollectionCreationCapacity(User owner) {
        var limits = subscriptionLimitService.limitsFor(owner);
        int maxCollections = limits.maxCollections();

        if (maxCollections == SubscriptionLimitService.UNLIMITED) {
            return null;
        }

        long currentCollections = subscriptionLimitService.countOwnedCollections(owner.getId());

        if (currentCollections < maxCollections) {
            return null;
        }

        LOG.warnf(
                "event=subscription.limit.collection ownerId=%s current=%d limit=%d",
                owner.getId(),
                currentCollections,
                maxCollections
        );

        return Response.status(Response.Status.CONFLICT)
                .entity(Map.of(
                        "code", "COLLECTION_LIMIT_REACHED",
                        "current", currentCollections,
                        "limit", maxCollections,
                        "plan", subscriptionLimitService.effectivePlan(owner).name()
                ))
                .build();
    }

    private Response validateInvitationCapacity(
            Collection collection,
            User owner,
            User candidate
    ) {
        if (owner == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("COLLECTION_OWNER_NOT_FOUND")
                    .build();
        }

        var limits = subscriptionLimitService.limitsFor(owner);
        int maxMembersPerCollection = limits.maxMembersPerCollection();

        if (maxMembersPerCollection != SubscriptionLimitService.UNLIMITED) {
            long pendingForCollection = countPendingInvitesForCollection(collection.getId());
            long reservedCollectionMembers = collection.getUsers().size() + pendingForCollection;

            if (reservedCollectionMembers >= maxMembersPerCollection) {
                LOG.warnf(
                        "event=subscription.limit.collection-members ownerId=%s collectionId=%s current=%d pending=%d limit=%d",
                        owner.getId(),
                        collection.getId(),
                        collection.getUsers().size(),
                        pendingForCollection,
                        maxMembersPerCollection
                );

                return Response.status(Response.Status.CONFLICT)
                        .entity(Map.of(
                                "code", "COLLECTION_MEMBER_LIMIT_REACHED",
                                "current", reservedCollectionMembers,
                                "limit", maxMembersPerCollection,
                                "plan", subscriptionLimitService.effectivePlan(owner).name()
                        ))
                        .build();
            }
        }

        if (subscriptionLimitService.effectivePlan(owner) != SubscriptionModel.SCHOOL) {
            return null;
        }

        int maxSchoolUsers = limits.maxSchoolUsers();
        if (maxSchoolUsers == SubscriptionLimitService.UNLIMITED) {
            return null;
        }

        long currentSchoolUsers = subscriptionLimitService.countTotalSchoolUsers(owner.getId());
        Set<UUID> currentMemberIds = currentOwnedCollectionMemberIds(owner.getId());
        Set<UUID> pendingRecipientIds = pendingOwnedCollectionRecipientIds(owner.getId());

        long pendingAdditionalUsers = pendingRecipientIds.stream()
                .filter(id -> !currentMemberIds.contains(id))
                .count();

        boolean candidateAlreadyCounted = currentMemberIds.contains(candidate.getId());
        boolean candidateAlreadyReserved = pendingRecipientIds.contains(candidate.getId());
        long additionalSeat = candidateAlreadyCounted || candidateAlreadyReserved ? 0L : 1L;

        if (currentSchoolUsers + pendingAdditionalUsers + additionalSeat <= maxSchoolUsers) {
            return null;
        }

        LOG.warnf(
                "event=subscription.limit.school-users ownerId=%s current=%d pending=%d limit=%d",
                owner.getId(),
                currentSchoolUsers,
                pendingAdditionalUsers,
                maxSchoolUsers
        );

        return Response.status(Response.Status.CONFLICT)
                .entity(Map.of(
                        "code", "SCHOOL_USER_LIMIT_REACHED",
                        "current", currentSchoolUsers + pendingAdditionalUsers,
                        "limit", maxSchoolUsers,
                        "plan", subscriptionLimitService.effectivePlan(owner).name()
                ))
                .build();
    }

    private Response validateAcceptanceCapacity(
            Collection collection,
            User owner,
            User candidate
    ) {
        if (owner == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("COLLECTION_OWNER_NOT_FOUND")
                    .build();
        }

        var limits = subscriptionLimitService.limitsFor(owner);
        int maxMembersPerCollection = limits.maxMembersPerCollection();

        if (maxMembersPerCollection != SubscriptionLimitService.UNLIMITED
                && collection.getUsers().size() >= maxMembersPerCollection) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of(
                            "code", "COLLECTION_MEMBER_LIMIT_REACHED",
                            "current", collection.getUsers().size(),
                            "limit", maxMembersPerCollection,
                            "plan", subscriptionLimitService.effectivePlan(owner).name()
                    ))
                    .build();
        }

        if (subscriptionLimitService.effectivePlan(owner) != SubscriptionModel.SCHOOL) {
            return null;
        }

        int maxSchoolUsers = limits.maxSchoolUsers();
        if (maxSchoolUsers == SubscriptionLimitService.UNLIMITED) {
            return null;
        }

        Set<UUID> currentMemberIds = currentOwnedCollectionMemberIds(owner.getId());

        if (currentMemberIds.contains(candidate.getId())) {
            return null;
        }

        long currentSchoolUsers = subscriptionLimitService.countTotalSchoolUsers(owner.getId());

        if (currentSchoolUsers < maxSchoolUsers) {
            return null;
        }

        return Response.status(Response.Status.CONFLICT)
                .entity(Map.of(
                        "code", "SCHOOL_USER_LIMIT_REACHED",
                        "current", currentSchoolUsers,
                        "limit", maxSchoolUsers,
                        "plan", subscriptionLimitService.effectivePlan(owner).name()
                ))
                .build();
    }

    private long countPendingInvitesForCollection(UUID collectionId) {
        return em.createQuery(
                        """
                        SELECT COUNT(i)
                        FROM CollectionInvite i
                        WHERE i.collection.id = :collectionId
                          AND i.type = :type
                          AND i.status = :status
                        """,
                        Long.class
                )
                .setParameter("collectionId", collectionId)
                .setParameter("type", InviteType.TEACHER_INVITATION)
                .setParameter("status", InviteStatus.PENDING)
                .getSingleResult();
    }

    private Set<UUID> currentOwnedCollectionMemberIds(UUID ownerId) {
        return new LinkedHashSet<>(
                em.createQuery(
                                """
                                SELECT DISTINCT member.id
                                FROM Collection c
                                JOIN c.users member
                                WHERE c.admin.id = :ownerId
                                """,
                                UUID.class
                        )
                        .setParameter("ownerId", ownerId)
                        .getResultList()
        );
    }

    private Set<UUID> pendingOwnedCollectionRecipientIds(UUID ownerId) {
        return new LinkedHashSet<>(
                em.createQuery(
                                """
                                SELECT DISTINCT i.recipient.id
                                FROM CollectionInvite i
                                WHERE i.collection.admin.id = :ownerId
                                  AND i.type = :type
                                  AND i.status = :status
                                """,
                                UUID.class
                        )
                        .setParameter("ownerId", ownerId)
                        .setParameter("type", InviteType.TEACHER_INVITATION)
                        .setParameter("status", InviteStatus.PENDING)
                        .getResultList()
        );
    }

    public Response inviteTeacher(UUID collectionId, UUID userId, String username) {
        Collection collection = em.find(Collection.class, collectionId);
        User sender = em.find(User.class, userId);
        User teacher = em.createQuery("SELECT t FROM User t WHERE t.username = :username", User.class)
                .setParameter("username", username)
                .getResultStream()
                .findFirst()
                .orElse(null);

        if (collection == null || sender == null || teacher == null) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Collection, sender or teacher not found").build();
        }

        if (!collection.getAdmin().getId().equals(userId)) {
            LOG.warnf("event=collection.invite.denied userId=%s collectionId=%s", userId, collectionId);
            return Response.status(Response.Status.FORBIDDEN).entity("Only the collection admin can invite teachers").build();
        }

        if (teacher.getId().equals(collection.getAdmin().getId())
                || collection.getUsers().stream().anyMatch(u -> u.getId().equals(teacher.getId()))) {
            return Response.status(Response.Status.BAD_REQUEST).entity("This user is already part of the collection").build();
        }

        Long openInviteCount = em.createQuery("""
                SELECT COUNT(i)
                FROM CollectionInvite i
                WHERE i.collection.id = :collectionId
                  AND i.recipient.id = :recipientId
                  AND i.type = :type
                  AND i.status = :status
                """, Long.class)
                .setParameter("collectionId", collectionId)
                .setParameter("recipientId", teacher.getId())
                .setParameter("type", InviteType.TEACHER_INVITATION)
                .setParameter("status", InviteStatus.PENDING)
                .getSingleResult();

        if (openInviteCount > 0) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("There is already an open invitation for this teacher")
                    .build();
        }

        User owner = em.find(
                User.class,
                collection.getAdmin().getId(),
                LockModeType.PESSIMISTIC_WRITE
        );

        em.refresh(owner);
        Response inviteCapacityError = validateInvitationCapacity(
                collection,
                owner,
                teacher
        );
        if (inviteCapacityError != null) {
            return inviteCapacityError;
        }

        CollectionInvite invite = new CollectionInvite(
                collection,
                sender,
                teacher,
                InviteType.TEACHER_INVITATION,
                ""
        );
        em.persist(invite);
        em.flush();

        notificationRepository.createNotification(
                teacher,
                sender,
                collection,
                NotificationType.COLLECTION_INVITATION,
                "Einladung zu " + collection.getName(),
                appendOptionalMessage(
                        sender.getUsername() + " hat dich eingeladen, der Schule " + collection.getName() + " beizutreten.",
                        ""
                ),
                null,
                invite.getId(),
                NotificationActionType.ACCEPT_INVITATION,
                NotificationActionType.DECLINE_INVITATION
        );

        LOG.infof("event=collection.invite.created userId=%s collectionId=%s recipientId=%s inviteId=%s",
                userId, collectionId, teacher.getId(), invite.getId());
        return Response.ok(toCollectionInviteDTO(invite)).build();
    }

    public Response respondToInvite(UUID inviteId, UUID userId, boolean accept) {
        CollectionInvite invite = em.find(CollectionInvite.class, inviteId);

        if (invite == null) {
            return Response.status(Response.Status.NOT_FOUND).entity("Invite not found").build();
        }

        if (!invite.getRecipient().getId().equals(userId)) {
            LOG.warnf("event=collection.invite.respond.denied userId=%s inviteId=%s", userId, inviteId);
            return Response.status(Response.Status.FORBIDDEN).entity("You are not allowed to respond to this invite").build();
        }

        if (invite.getStatus() != InviteStatus.PENDING) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Invite was already processed").build();
        }

        Collection collection = invite.getCollection();
        User recipient = invite.getRecipient();
        User sender = invite.getSender();

        if (accept) {
            boolean alreadyMember = collection.getAdmin().getId().equals(recipient.getId())
                    || collection.getUsers().stream().anyMatch(u -> u.getId().equals(recipient.getId()));

            if (!alreadyMember) {
                User owner = em.find(
                        User.class,
                        collection.getAdmin().getId(),
                        LockModeType.PESSIMISTIC_WRITE
                );

                em.refresh(owner);
                Response acceptanceCapacityError = validateAcceptanceCapacity(
                        collection,
                        owner,
                        recipient
                );
                if (acceptanceCapacityError != null) {
                    return acceptanceCapacityError;
                }

                collection.getUsers().add(recipient);
                em.merge(collection);
            }

            notificationRepository.markRelatedNotificationsAsHandled(invite.getId());

            invite.setStatus(InviteStatus.ACCEPTED);
            invite.setDecidedAt(AppTime.now());
            em.merge(invite);

            notificationRepository.createNotification(
                    sender, recipient, collection,
                    NotificationType.INVITATION_ACCEPTED,
                    null, null,
                    "/collection/" + collection.getId(),
                    invite.getId(),
                    null, null
            );
        } else {
            notificationRepository.markRelatedNotificationsAsHandled(invite.getId());

            invite.setStatus(InviteStatus.DECLINED);
            invite.setDecidedAt(AppTime.now());
            em.merge(invite);

            notificationRepository.createNotification(
                    sender, recipient, collection,
                    NotificationType.INVITATION_DECLINED,
                    null, null,
                    "/collection/" + collection.getId(),
                    invite.getId(),
                    null, null
            );
        }

        LOG.infof("event=collection.invite.responded userId=%s collectionId=%s inviteId=%s accepted=%s",
                userId, collection.getId(), inviteId, accept);
        return Response.ok(toCollectionInviteDTO(invite)).build();
    }

    public Response updateCollectionSettings(UUID collectionId, UUID userId, String newName) {
        Collection collection = em.find(Collection.class, collectionId);

        if (collection == null) {
            return Response.status(Response.Status.NOT_FOUND).entity("Collection not found").build();
        }

        if (!collection.getAdmin().getId().equals(userId)) {
            return Response.status(Response.Status.FORBIDDEN).entity("Only the collection admin can update the collection").build();
        }

        if (newName == null || newName.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Collection name must not be empty").build();
        }

        String cleanedName = newName.trim();

        Long existing = em.createQuery("""
                SELECT COUNT(s)
                FROM Collection s
                WHERE s.admin.id = :userId
                  AND LOWER(s.name) = LOWER(:name)
                  AND s.id <> :collectionId
                """, Long.class)
                .setParameter("userId", userId)
                .setParameter("name", cleanedName)
                .setParameter("collectionId", collectionId)
                .getSingleResult();

        if (existing > 0) {
            return Response.status(Response.Status.BAD_REQUEST).entity("A collection with this name already exists").build();
        }

        collection.setName(cleanedName);
        em.merge(collection);

        CollectionSocket.broadcast(collectionId);
        LOG.infof("event=collection.settings.updated userId=%s collectionId=%s", userId, collectionId);

        return Response.ok(collection.toDTO()).build();
    }

    public Response getFocusList(UUID collectionId, UUID userId) {
        Collection collection = em.find(Collection.class, collectionId);

        if(!collection.getAdmin().getId().equals(userId) &&
                collection.getUsers().stream().noneMatch(u -> u.getId().equals(userId))) {
            return Response.status(Response.Status.FORBIDDEN).entity("Only members of the collection can access the focus list").build();
        }

        List<Focus> focusList = em.createQuery("SELECT s.focusList FROM Collection s WHERE s.id = :id order by s.id", Focus.class)
                .setParameter("id", collectionId)
                .getResultList();

        return Response.ok(focusList).build();
    }

    public Response addFocus(UUID collectionId, Focus f, UUID userId) {
        Collection collection = em.find(Collection.class, collectionId);

        if(!collection.getAdmin().getId().equals(userId) &&
                collection.getUsers().stream().noneMatch(u -> u.getId().equals(userId))) {
            return Response.status(Response.Status.FORBIDDEN).entity("Only members of the collection can access the focus list").build();
        }

        Focus focus = new Focus(f.getLabel());
        em.persist(focus);

        collection.getFocusList().add(focus);
        em.merge(collection);

        CollectionSocket.broadcast(collectionId);

        return Response.ok(focus).build();
    }

    public Response deleteFocus(UUID collectionId, UUID focusId, UUID userId) {
        Collection collection = em.find(Collection.class, collectionId);

        if(!collection.getAdmin().getId().equals(userId) &&
                collection.getUsers().stream().noneMatch(u -> u.getId().equals(userId))) {
            return Response.status(Response.Status.FORBIDDEN).entity("Only members of the collection can access the focus list").build();
        }

        Focus focus = em.find(Focus.class, focusId);

        collection.getFocusList().remove(focus);

        List<Example> exampleList = em.createQuery(
                        "select e from Example e where :f MEMBER OF e.focusList", Example.class)
                .setParameter("f", focus)
                .getResultList();

        for (Example e : exampleList) {
            e.getFocusList().remove(focus);
        }

        em.remove(focus);

        CollectionSocket.broadcast(collectionId);

        return Response.ok().build();
    }

    public Response getCollectionLogo(UUID collectionId, UUID userId) {
        String objectName = getCollectionUrl(collectionId);
        if (objectName == null || objectName.isBlank()) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }

        MediaStorageService.StoredImage image = mediaStorageService.loadImage(objectName);
        if (image == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }

        return Response.ok(image.data()).type(image.contentType()).build();
    }

    public Response uploadCollectionLogo(UUID collectionId, UUID userId, FileUpload file) {
        if (file == null) {
            return Response.status(Response.Status.BAD_REQUEST).entity("No file uploaded").build();
        }


        String contentType = file.contentType() == null ? "" : file.contentType().toLowerCase();
        if (!ALLOWED_IMAGE_TYPES.contains(contentType)) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Use JPG, PNG or WEBP.").build();
        }
        if (contentType == null || !contentType.startsWith("image/")) {
            return Response.status(Response.Status.BAD_REQUEST).entity("Uploaded file must be an image").build();
        }

        try {
            if (Files.size(file.uploadedFile()) > MAX_PROFILE_IMAGE_SIZE) {
                return Response.status(Response.Status.BAD_REQUEST).entity("File is too big. Max. 2 MB.").build();
            }

            String objectName = mediaStorageService.uploadCollectionLogo(collectionId, file.uploadedFile());
            return updateCollectionLogo(collectionId, userId, objectName);
        } catch (IOException e) {
            LOG.errorf(e, "event=collection.logo.upload.failed userId=%s collectionId=%s", userId, collectionId);
            return Response.serverError().entity("Logo upload failed").build();
        }
    }



    private String appendOptionalMessage(String baseMessage, String customMessage) {
        if (customMessage == null || customMessage.isBlank()) {
            return baseMessage;
        }

        return baseMessage + "\n\nMessage: " + customMessage.trim();
    }

    public String getCollectionUrl(UUID id) {
        Collection collection = em.find(Collection.class, id);
        if (collection == null) {
            return null;
        }

        return collection.getLogoUrl();
    }

    private CollectionInviteDTO toCollectionInviteDTO(CollectionInvite invite) {
        return new CollectionInviteDTO(
                invite.getId(),
                invite.getCollection().toDTO(),
                invite.getSender().toUserDTO(),
                invite.getRecipient().toUserDTO(),
                invite.getType(),
                invite.getStatus(),
                invite.getMessage(),
                invite.getCreatedAt(),
                invite.getDecidedAt()
        );
    }

    public boolean isUserPartOfCollection(UUID collectionId, UUID userId) {
        Collection collection = em.find(Collection.class, collectionId);
        if (collection == null) {
            return false;
        }

        return collection.getAdmin().getId().equals(userId) ||
                collection.getUsers().stream().anyMatch(u -> u.getId().equals(userId));
    }
}