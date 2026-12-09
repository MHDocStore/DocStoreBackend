package com.qicard.docstore.modules.support.service;

import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.infrastructure.push.PushNotificationService;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.orders.repository.OrderRepository;
import com.qicard.docstore.modules.streaming.service.DashboardEventBus;
import com.qicard.docstore.modules.support.dto.request.*;
import com.qicard.docstore.modules.support.dto.response.StaffOptionResponse;
import com.qicard.docstore.modules.support.dto.response.TicketResponse;
import com.qicard.docstore.modules.support.dto.response.TicketStatsResponse;
import com.qicard.docstore.modules.support.entity.SupportTicket;
import com.qicard.docstore.modules.support.enums.TicketStatus;
import com.qicard.docstore.modules.support.mapper.TicketMapper;
import com.qicard.docstore.modules.support.repository.SupportTicketRepository;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.repository.MerchantRepository;
import com.qicard.docstore.modules.users.repository.UserRepository;
import com.qicard.docstore.modules.users.service.UserPermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A ticket is two fixed pieces of text — the raiser's complaint and (once given) staff's single
 * reply — not a message thread. Posting the reply is the only way a ticket closes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SupportTicketService {

    private static final List<TicketStatus> OPEN_LIKE_STATUSES =
            List.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS);

    private final SupportTicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final MerchantRepository merchantRepository;
    private final TicketMapper ticketMapper;
    private final DashboardEventBus eventBus;
    private final UserPermissionService userPermissionService;
    private final PushNotificationService pushNotificationService;

    // ==================== RAISER ====================

    @Transactional
    public TicketResponse createTicket(UUID raiserId, CreateTicketRequest request) {
        User raiser = userRepository.findById(raiserId)
                .orElseThrow(() -> DocStoreException.notFound("User not found: " + raiserId));

        Order order = null;
        if (request.getOrderId() != null) {
            order = orderRepository.findById(request.getOrderId())
                    .orElseThrow(() -> DocStoreException.notFound("Order not found: " + request.getOrderId()));
        }

        SupportTicket ticket = SupportTicket.builder()
                .user(raiser)
                .order(order)
                .category(request.getCategory())
                .complaintBody(request.getDescription())
                .status(TicketStatus.OPEN)
                .build();
        ticket = ticketRepository.save(ticket);

        log.info("Ticket {} created by user {}", ticket.getId(), raiserId);
        TicketResponse response = ticketMapper.toResponse(ticket);
        eventBus.publishTicketCreated(merchantIdOf(raiser), response);

        return response;
    }

    @Transactional(readOnly = true)
    public Page<TicketResponse> getMyTickets(UUID raiserId, int page, int size) {
        Page<SupportTicket> tickets = ticketRepository.findByUserIdOrderByCreatedAtDesc(
                raiserId, PageRequest.of(page, size));
        return tickets.map(ticketMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public TicketResponse getTicket(UUID ticketId, DocStorePrincipal principal) {
        SupportTicket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> DocStoreException.notFound("Ticket not found: " + ticketId));

        boolean isStaff = principal.role() == UserRole.ADMIN || principal.role() == UserRole.SUPPORT;
        if (!isStaff && !ticket.getUser().getId().equals(principal.userId())) {
            throw DocStoreException.forbidden("You do not have access to this ticket");
        }

        return ticketMapper.toResponse(ticket);
    }

    // ==================== STAFF ====================

    @Transactional(readOnly = true)
    public Page<TicketResponse> listTickets(TicketFilterRequest filter, DocStorePrincipal principal, int page, int size) {
        UUID assignedTo = filter.isAssignedToMe() ? principal.userId() : null;
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<SupportTicket> tickets = ticketRepository.findForStaffQueue(
                filter.getStatuses(), filter.getPriority(), assignedTo, filter.isUnassignedOnly(),
                filter.getSearchTerm(), pageable);

        return tickets.map(ticketMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public TicketStatsResponse getStats(DocStorePrincipal principal) {
        return TicketStatsResponse.builder()
                .open(ticketRepository.countByStatus(TicketStatus.OPEN))
                .inProgress(ticketRepository.countByStatus(TicketStatus.IN_PROGRESS))
                .closed(ticketRepository.countByStatus(TicketStatus.CLOSED))
                .assignedToMe(ticketRepository.countByAssignedToIdAndStatusIn(principal.userId(), OPEN_LIKE_STATUSES))
                .build();
    }

    @Transactional
    public TicketResponse assignTicket(UUID ticketId, AssignTicketRequest request, DocStorePrincipal principal) {
        SupportTicket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> DocStoreException.notFound("Ticket not found: " + ticketId));
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw DocStoreException.badRequest("This ticket is already closed");
        }

        UUID assigneeId = request.getAssigneeId() != null ? request.getAssigneeId() : principal.userId();

        // Picking up an UNASSIGNED ticket for yourself is open to anyone with ticket access.
        // Anything else — assigning to someone else, or taking over a ticket a colleague already
        // has (even onto yourself) — needs the extra SUPPORT_ASSIGN_TICKETS permission, since
        // both are really "reassignment", not just claiming unclaimed work.
        boolean isUnclaimedSelfPickup = ticket.getAssignedTo() == null && assigneeId.equals(principal.userId());
        if (!isUnclaimedSelfPickup) {
            userPermissionService.requireFeature(principal.userId(), "SUPPORT_ASSIGN_TICKETS");
        }

        User assignee = userRepository.findById(assigneeId)
                .orElseThrow(() -> DocStoreException.notFound("User not found: " + assigneeId));
        if (assignee.getRole() != UserRole.SUPPORT && assignee.getRole() != UserRole.ADMIN) {
            throw DocStoreException.badRequest("Tickets can only be assigned to SUPPORT or ADMIN staff");
        }

        // Assigning is "someone's picked this up" — moves OPEN to IN_PROGRESS. The only
        // further transition from here is CLOSED, via replyAndClose.
        ticket.setAssignedTo(assignee);
        if (ticket.getStatus() == TicketStatus.OPEN) {
            ticket.setStatus(TicketStatus.IN_PROGRESS);
        }
        ticket = ticketRepository.save(ticket);

        log.info("Ticket {} assigned to {} by {}", ticketId, assigneeId, principal.userId());
        TicketResponse response = ticketMapper.toResponse(ticket);
        eventBus.publishTicketStatusChanged(merchantIdOf(ticket.getUser()), response);

        return response;
    }

    /** Staff's one reply — posting it closes the ticket. There is no back-and-forth thread. */
    @Transactional
    public TicketResponse replyAndClose(UUID ticketId, ReplyTicketRequest request, DocStorePrincipal principal) {
        SupportTicket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> DocStoreException.notFound("Ticket not found: " + ticketId));
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw DocStoreException.badRequest("This ticket already has a reply");
        }

        User staff = userRepository.findById(principal.userId())
                .orElseThrow(() -> DocStoreException.notFound("User not found: " + principal.userId()));

        if (ticket.getAssignedTo() == null) {
            ticket.setAssignedTo(staff);
        }
        ticket.setReplyBody(request.getBody());
        ticket.setRepliedBy(staff);
        ticket.setRepliedAt(OffsetDateTime.now());
        ticket.setStatus(TicketStatus.CLOSED);
        ticket = ticketRepository.save(ticket);

        log.info("Ticket {} replied to and closed by {}", ticketId, principal.userId());
        TicketResponse response = ticketMapper.toResponse(ticket);
        eventBus.publishTicketStatusChanged(merchantIdOf(ticket.getUser()), response);

        pushNotificationService.sendTicketReplied(ticket.getUser(), ticket);

        return response;
    }

    /**
     * Staff list — used both by the "assign this ticket to..." dropdown (SUPPORT_ASSIGN_TICKETS
     * only, gated on the actual assign action, not here) and by the "filter tickets by assignee"
     * search available to any staff with ticket access. Open to any ADMIN/SUPPORT caller;
     * listing who's on the team isn't sensitive, only reassigning their work is.
     */
    @Transactional(readOnly = true)
    public List<StaffOptionResponse> listAssignableStaff(DocStorePrincipal principal) {
        return userRepository.findByRoleInOrderByCreatedAtDesc(List.of(UserRole.ADMIN, UserRole.SUPPORT))
                .stream()
                .map(ticketMapper::toStaffOption)
                .collect(Collectors.toList());
    }

    // ==================== helpers ====================

    /** Null for a non-merchant raiser (e.g. a doctor) — the event bus treats that as global-only delivery. */
    private UUID merchantIdOf(User user) {
        if (user.getRole() != UserRole.MERCHANT) return null;
        return merchantRepository.findByUserId(user.getId()).map(Merchant::getId).orElse(null);
    }
}
