package com.lirmo.multitenate.shared.entities;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

import static jakarta.persistence.GenerationType.UUID;

@AllArgsConstructor
@NoArgsConstructor
@SuperBuilder
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)

public class BaseEntity {
  @Id
  @GeneratedValue(strategy = UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private String id;

  @CreatedDate
  @Column(name = "created_at",nullable = false,updatable = false)
  private Instant createdAt;

  @CreatedBy
  @Column(name = "created_by",updatable = false,nullable = false)
  private String createdBy;


  @LastModifiedBy
  @Column(name = "updated_by",insertable = false)
  private String updatedBy;

  @LastModifiedDate
  @Column(name = "updated_at",insertable = false)
  private Instant updatedAt;

  @Column(name = "deleted",nullable = false)
  private Boolean deleted;

  @Version
  @Column(name = "version", nullable = false)
  private Long version;

  @PrePersist
  public void onCreate(){
    if(this.deleted==null){
      this.deleted =false;
    }

  }

}
