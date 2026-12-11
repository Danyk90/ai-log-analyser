package com.epam.loganalyser.server.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ErrorGroupRepository extends JpaRepository<ErrorGroup, String> {

    List<ErrorGroup> findAllByOrderByLastSeenDesc();
}
