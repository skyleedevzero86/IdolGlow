package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveSchool
import org.springframework.data.jpa.repository.JpaRepository

interface ArchiveSchoolJpaRepository : JpaRepository<ArchiveSchool, Long>
