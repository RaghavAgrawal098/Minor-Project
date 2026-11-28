package com.kyro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "institutions", indexes = {
        @Index(name = "ix_institutions_name", columnList = "name")
})
@Getter
@Setter
@NoArgsConstructor
public class Institution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);

    @OneToMany(mappedBy = "institution", cascade = CascadeType.ALL)
    private List<User> users = new ArrayList<>();

    public Institution(String name) {
        this.name = name;
        this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
