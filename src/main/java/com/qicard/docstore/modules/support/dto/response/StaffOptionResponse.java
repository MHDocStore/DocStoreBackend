package com.qicard.docstore.modules.support.dto.response;

import com.qicard.docstore.modules.users.enums.UserRole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** One entry in the "assign this ticket to..." dropdown. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffOptionResponse {

    private UUID id;
    private String name;
    private UserRole role;
}
