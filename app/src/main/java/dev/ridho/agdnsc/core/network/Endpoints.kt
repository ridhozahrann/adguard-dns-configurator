package dev.ridho.agdnsc.core.network

object Endpoints {
    const val USER = "v1/user"
    const val ACCOUNTS = "v1/accounts"
    const val LICENSE = "v1/account/license"
    const val FILTER_LISTS = "v2/filter_lists"
    const val WEB_SERVICES = "v1/web_services"
    const val QUERY_LOG = "v1/query_log"
    const val STATS_TIME = "v1/stats/time"
    const val STATS_DOMAINS = "v1/stats/domains"
    const val STATS_DEVICES = "v1/stats/devices"
    const val STATS_COMPANIES = "v1/stats/companies"
    const val STATS_CATEGORIES = "v1/stats/categories"
    const val STATS_COUNTRIES = "v1/stats/countries"
    const val STATS_FILTER_LISTS = "v1/stats/filter_lists"
    const val DEVICES_V2 = "v2/devices"
    const val DEVICES_V1 = "v1/devices"

    fun device(deviceId: String) = "v1/devices/$deviceId"
    fun deviceSettings(deviceId: String) = "v1/devices/$deviceId/settings"
    fun deviceDohPassword(deviceId: String) = "v1/devices/$deviceId/doh_password"
    fun deviceDohPasswordReset(deviceId: String) = "v1/devices/$deviceId/doh_password/reset"
    fun deviceDedicated(deviceId: String) = "v1/devices/$deviceId/dedicated_addresses"
    fun deviceDedicatedIpv4(deviceId: String) = "v1/devices/$deviceId/dedicated_addresses/ipv4"
    fun deviceDohMobileConfig(deviceId: String) = "v1/devices/$deviceId/doh.mobileconfig"
    fun deviceDotMobileConfig(deviceId: String) = "v1/devices/$deviceId/dot.mobileconfig"
    const val LIMITS = "v1/account/limits"
    const val DNS_SERVERS_V2 = "v2/dns_servers"
    const val DNS_SERVERS_V1 = "v1/dns_servers"

    fun settings(serverId: String) = "v1/dns_servers/$serverId/settings"
    fun server(serverId: String) = "v1/dns_servers/$serverId"
}
