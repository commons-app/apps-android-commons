package fr.free.nrw.commons.utils.model

enum class ConnectionType(
    private val text: String,
) {
    WIFI_NETWORK("wifi"),
    CELLULAR("cellular"),
    ETHERNET("ethernet"),
    UNKNOWN("unknown"),
    NO_INTERNET("no-internet"),
    ;

    override fun toString(): String = text
}
