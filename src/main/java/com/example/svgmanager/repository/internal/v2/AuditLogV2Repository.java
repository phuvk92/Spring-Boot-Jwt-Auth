package com.example.svgmanager.repository.internal.v2;

import com.example.svgmanager.entity.v2.AuditLogV2;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditLogV2Repository extends JpaRepository<AuditLogV2, Long>, JpaSpecificationExecutor<AuditLogV2> {
}
