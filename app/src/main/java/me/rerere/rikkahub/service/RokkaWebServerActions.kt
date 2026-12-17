package me.rerere.rikkahub.service

/**
 * Rokka: intent actions under the fork's application ID, so automation apps such as Tasker can start and stop the
 * web server without colliding with upstream's actions. [WebServerService] handles them like its own.
 */
object RokkaWebServerActions {
    const val ACTION_START = "fi.naskali.rokkahub.action.WEB_SERVER_START"
    const val ACTION_STOP = "fi.naskali.rokkahub.action.WEB_SERVER_STOP"
}
