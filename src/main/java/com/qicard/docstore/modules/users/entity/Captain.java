package com.qicard.docstore.modules.users.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "CAPTAINS")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class Captain {
    @Id
    @Column(nullable = false)
    private String phone;

    @Column
    private String name;
}
