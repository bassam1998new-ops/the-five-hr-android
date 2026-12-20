package space.thefive.hr.mobile

/**
 * What the workplace screens ask of the server: one read of the office.
 *
 * The read answers the door, the space, the published layout's rooms (with their place on the
 * floor), the safe directory, whether presence is live, and any recordings the person may see. The
 * integrator supplies the implementation on the shared session client; nothing here reaches the
 * transport itself.
 */
internal interface WorkplaceApi {
    suspend fun office(): MobileHttpResult
}
