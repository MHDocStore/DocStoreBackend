package com.qicard.docstore.modules.support.repository;

import com.qicard.docstore.modules.support.entity.SupportTicket;
import com.qicard.docstore.modules.support.enums.TicketPriority;
import com.qicard.docstore.modules.support.enums.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SupportTicketRepository extends JpaRepository<SupportTicket, UUID> {

    // ==================== RAISER QUERIES ====================

    Page<SupportTicket> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Optional<SupportTicket> findByIdAndUserId(UUID ticketId, UUID userId);

    // ==================== STAFF QUEUE ====================

    /**
     * Staff ticket queue with optional filters. {@code searchTerm} matches either the raiser's OR
     * the assignee's profile full name (case-insensitive substring) — one free-text box covers
     * both "find this merchant/doctor's ticket" and "find tickets assigned to this staff member",
     * so there's no separate assignee picker widget. Matches profile.fullName the same way
     * OrderRepository's admin search does, NOT phone/email, which are pgcrypto-encrypted columns
     * and unsafe to LIKE-match via JPQL.
     */
    @Query("""
        SELECT t FROM SupportTicket t
        LEFT JOIN t.user u
        LEFT JOIN u.profile p
        LEFT JOIN t.assignedTo a
        LEFT JOIN a.profile ap
        WHERE (:statuses IS NULL OR t.status IN :statuses)
          AND (:priority IS NULL OR t.priority = :priority)
          AND (:assignedTo IS NULL OR t.assignedTo.id = :assignedTo)
          AND (:unassignedOnly = FALSE OR t.assignedTo IS NULL)
          AND (:searchTerm IS NULL
               OR LOWER(p.fullName)  LIKE LOWER(CONCAT('%', CAST(:searchTerm AS string), '%'))
               OR LOWER(ap.fullName) LIKE LOWER(CONCAT('%', CAST(:searchTerm AS string), '%')))
        ORDER BY t.createdAt DESC
        """)
    Page<SupportTicket> findForStaffQueue(@Param("statuses") java.util.List<TicketStatus> statuses,
                                          @Param("priority") TicketPriority priority,
                                          @Param("assignedTo") UUID assignedTo,
                                          @Param("unassignedOnly") boolean unassignedOnly,
                                          @Param("searchTerm") String searchTerm,
                                          Pageable pageable);

    // ==================== DASHBOARD COUNTERS ====================

    long countByStatus(TicketStatus status);

    long countByStatusIn(java.util.List<TicketStatus> statuses);

    long countByAssignedToIdAndStatusIn(UUID assignedToId, java.util.List<TicketStatus> statuses);
}
