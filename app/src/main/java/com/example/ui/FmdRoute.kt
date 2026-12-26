package com.example.ui

import kotlinx.serialization.Serializable

@Serializable
sealed interface FmdRoute {
    @Serializable data object Protect : FmdRoute
    @Serializable data object Commands : FmdRoute
    @Serializable data object Transports : FmdRoute
    @Serializable data object Settings : FmdRoute
    @Serializable data object StolenConfig : FmdRoute
    @Serializable data object GeneralSettings : FmdRoute
    @Serializable data object CustomServer : FmdRoute
    @Serializable data object FmdServer : FmdRoute
    @Serializable data object AccessControl : FmdRoute
    @Serializable data object CellLocation : FmdRoute
    @Serializable data object Appearance : FmdRoute
    @Serializable data object Logs : FmdRoute
    @Serializable data object Troubleshooting : FmdRoute
    @Serializable data object SetupWarnings : FmdRoute
    @Serializable data object About : FmdRoute
}
