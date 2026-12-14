package com.kodekerdos.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A product category, e.g. "Electronics" or "Books".
 *
 * <p>Deliberately small: the whole point of this project is to learn how the
 * PRODUCT reads are cached in Redis, so categories stay simple.</p>
 *
 * <p>This class is a JPA entity = a Java class mapped to the {@code categories}
 * table. Hibernate creates/updates the table for us because we set
 * {@code spring.jpa.hibernate.ddl-auto=update} in application.yml.</p>
 */
@Entity
@Table(name = "categories")
public class Category {

    /** Primary key. IDENTITY = MySQL AUTO_INCREMENT. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    /** JPA requires a no-argument constructor. */
    protected Category() {
    }

    public Category(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
