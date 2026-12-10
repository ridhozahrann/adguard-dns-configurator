package dev.ridho.agdnsc.domain.model

data class HealthReport(
    val score: Int,
    val findings: List<Finding>
) {
    val severity: Severity
        get() = when {
            score >= 80 -> Severity.GOOD
            score >= 50 -> Severity.WARNING
            else -> Severity.CRITICAL
        }
}

enum class Severity { GOOD, WARNING, CRITICAL }

data class Finding(
    val id: String,
    val weight: Int,
    val severity: Severity,
    val fix: FixAction? = null,
    /** Optional value for the detail text, for example the quota percentage. */
    val arg: String? = null
)

sealed interface FixAction {
    data class SetProtection(val enabled: Boolean) : FixAction
    data class SetSafebrowsing(val enabled: Boolean) : FixAction
    data class SetBlockingMode(val mode: BlockingMode) : FixAction
    data class SetUserRulesEnabled(val enabled: Boolean) : FixAction
    data class SetBlockPrivateRelay(val enabled: Boolean) : FixAction
    data object OpenUserRules : FixAction
    data object OpenFilters : FixAction
    data object OpenDevices : FixAction
    data object None : FixAction
}

enum class ConnectionStatus {
    UNKNOWN,
    BLOCKED,
    NOT_BLOCKED,
    INCONCLUSIVE
}
