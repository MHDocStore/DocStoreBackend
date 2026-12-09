package com.qicard.docstore.modules.users.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;

@Entity
@Table(name = "permission_group")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Slf4j
public class PermissionGroup{

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column
    private String groupName;

    @Column
    private String features;

    public Set<String> getFeatures() {
        if (features == null || features.isBlank()) {
            return Collections.emptySet();
        }
        return Arrays.stream(features.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    public void setFeatures(Set<String> featureSet){
        // Convert features set to comma-separated string
        features = String.join(",", featureSet);
    }

}
