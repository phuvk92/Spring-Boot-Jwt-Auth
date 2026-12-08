package com.example.svgmanager.repository;

import com.example.svgmanager.entity.UserSessionEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface UserSessionEventRepository extends JpaRepository<UserSessionEvent, Long>, JpaSpecificationExecutor<UserSessionEvent> {
}
