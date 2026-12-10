package dev.ridho.agdnsc.core.network

object Endpoints {
    const val USER = "v1/user"
    const val ACCOUNTS = "v1/accounts"
    const val LICENSE = "v1/account/license"
    const val FILTER_LISTS = "v2/filter_lists"
    const val WEB_SERVICES = "v1/web_services"
    const val LIMITS = "v1/account/limits"
    const val DNS_SERVERS_V2 = "v2/dns_servers"
    const val DNS_SERVERS_V1 = "v1/dns_servers"

    fun settings(serverId: String) = "v1/dns_servers/$serverId/settings"
    fun server(serverId: String) = "v1/dns_servers/$serverId"
}
