package com.sleekydz86.idolglow.ops.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.LocalDateTime

@Entity
@Table(
    name = "ops_recovery_job",
    uniqueConstraints = [UniqueConstraint(name = "uk_ops_recovery_job_request", columnNames = ["change_request_id"])],
    indexes = [Index(name = "idx_ops_recovery_job_status", columnList = "status, next_attempt_at")],
)
class OpsRecoveryJob(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "change_request_id", nullable = false)
    val changeRequestId: Long,
    @Column(name = "incident_id", nullable = false)
    val incidentId: Long,
    @Column(name = "applied_by_user_id", nullable = false)
    val appliedByUserId: Long,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    val status: OpsRecoveryJobStatus = OpsRecoveryJobStatus.PENDING,
    @Column(length = 36)
    val owner: String? = null,
    @Column(name = "lease_until")
    val leaseUntil: LocalDateTime? = null,
    @Column(nullable = false)
    val attempts: Int = 0,
    @Column(name = "next_attempt_at", nullable = false)
    val nextAttemptAt: LocalDateTime,
    @Column(name = "dependency_wait_started_at")
    val dependencyWaitStartedAt: LocalDateTime? = null,
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    val outcome: OpsRecoveryOutcome? = null,
    @Column(name = "failure_reason", length = 60)
    val failureReason: String? = null,
    @Column(name = "finished_at")
    val finishedAt: LocalDateTime? = null,
) : BaseEntity()

@Entity
@Table(
    name = "ops_recovery_job_item",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_ops_recovery_job_item", columnNames = ["job_id", "dead_letter_id"]),
    ],
)
class OpsRecoveryJobItem(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "job_id", nullable = false)
    val jobId: Long,
    @Column(name = "dead_letter_id", nullable = false)
    val deadLetterId: Long,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    val status: OpsRecoveryItemStatus = OpsRecoveryItemStatus.PENDING,
    @Column(name = "error_type", length = 80)
    val errorType: String? = null,
    @Column(nullable = false)
    val retryable: Boolean = true,
) : BaseEntity()
