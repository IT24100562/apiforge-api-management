package com.apiforge.repository;

import com.apiforge.entity.Api;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiRepository extends JpaRepository<Api, Long> {

    long countByStatusIgnoreCase(String status);
}