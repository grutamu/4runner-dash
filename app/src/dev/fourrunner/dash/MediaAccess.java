package dev.fourrunner.dash;

import android.service.notification.NotificationListenerService;

/** Does nothing with notifications. It exists because Android ties seeing other apps' media to this permission. */
public class MediaAccess extends NotificationListenerService { }
