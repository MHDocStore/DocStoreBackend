package com.qicard.docstore.modules.support.mapper;

import com.qicard.docstore.modules.support.dto.response.StaffOptionResponse;
import com.qicard.docstore.modules.support.dto.response.TicketResponse;
import com.qicard.docstore.modules.support.entity.SupportTicket;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.repository.MerchantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Maps {@link SupportTicket} to {@link TicketResponse}.
 *
 * <p>The raiser's (and staff's) display name resolves to their store name (MERCHANT) or profile
 * full name (any other role, e.g. DOCTOR) — same "who is this" question
 * {@code OrderMapper.mapCustomer} answers for orders, just widened to cover merchant raisers too.
 */
@Component
@RequiredArgsConstructor
public class TicketMapper {

    private final MerchantRepository merchantRepository;

    public TicketResponse toResponse(SupportTicket ticket) {
        if (ticket == null) return null;

        return TicketResponse.builder()
                .id(ticket.getId())
                .category(ticket.getCategory())
                .status(ticket.getStatus())
                .priority(ticket.getPriority())
                .orderId(ticket.getOrder() != null ? ticket.getOrder().getId() : null)
                .raiserId(ticket.getUser().getId())
                .raiserName(displayName(ticket.getUser()))
                .raiserPhone(ticket.getUser().getPhone())
                .assignedToId(ticket.getAssignedTo() != null ? ticket.getAssignedTo().getId() : null)
                .assignedToName(ticket.getAssignedTo() != null ? displayName(ticket.getAssignedTo()) : null)
                .slaDueAt(ticket.getSlaDueAt())
                .createdAt(ticket.getCreatedAt())
                .updatedAt(ticket.getUpdatedAt())
                .complaintBody(ticket.getComplaintBody())
                .replyBody(ticket.getReplyBody())
                .repliedById(ticket.getRepliedBy() != null ? ticket.getRepliedBy().getId() : null)
                .repliedByName(ticket.getRepliedBy() != null ? displayName(ticket.getRepliedBy()) : null)
                .repliedAt(ticket.getRepliedAt())
                .build();
    }

    public StaffOptionResponse toStaffOption(User user) {
        return StaffOptionResponse.builder()
                .id(user.getId())
                .name(displayName(user))
                .role(user.getRole())
                .build();
    }

    private String displayName(User user) {
        if (user.getRole() == UserRole.MERCHANT) {
            return merchantRepository.findByUserId(user.getId())
                    .map(m -> m.getStoreName())
                    .orElse(user.getPhone());
        }
        return user.getProfile() != null && user.getProfile().getFullName() != null
                ? user.getProfile().getFullName()
                : user.getPhone();
    }
}
