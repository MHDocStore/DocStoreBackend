package com.qicard.docstore.modules.catalog.entity;

import com.qicard.docstore.common.base.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "brands")
@Getter
@Setter
public class Brand extends BaseEntity{
    @Column(name = "name")
    private String name;

    @Column(name = "logo_url")
    private String logoUrl;
}