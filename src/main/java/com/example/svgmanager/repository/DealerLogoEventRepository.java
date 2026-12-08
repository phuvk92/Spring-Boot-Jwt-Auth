package com.example.svgmanager.repository;

import com.example.svgmanager.entity.DealerLogoEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface DealerLogoEventRepository extends JpaRepository<DealerLogoEvent, Long>, JpaSpecificationExecutor<DealerLogoEvent> {

    Page<DealerLogoEvent> findByDealerIdOrderByCreatedAtDesc(Long dealerId, Pageable pageable);

    Page<DealerLogoEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
