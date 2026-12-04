/*
 * Copyright (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.settings.rear

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class RearNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        RearDisplay.listener = this
        RearDisplay.onNotificationRemoved?.invoke(null)
    }

    override fun onListenerDisconnected() {
        if (RearDisplay.listener == this) RearDisplay.listener = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        if (eligible(sbn, rankingMap)) RearDisplay.onNotificationPosted?.invoke(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        RearDisplay.onNotificationRemoved?.invoke(sbn.key)
    }

    fun active(): List<StatusBarNotification> {
        val rankingMap = runCatching { currentRanking }.getOrNull() ?: return emptyList()
        return runCatching { activeNotifications }.getOrNull().orEmpty()
            .filter { eligible(it, rankingMap) }
            .sortedByDescending { it.postTime }
    }

    private fun eligible(sbn: StatusBarNotification, rankingMap: RankingMap): Boolean {
        val notification = sbn.notification
        if (sbn.packageName == packageName || sbn.isOngoing || !sbn.isClearable) return false
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (notification.category == Notification.CATEGORY_TRANSPORT) return false
        val ranking = Ranking()
        return !rankingMap.getRanking(sbn.key, ranking) ||
            ranking.importance >= NotificationManager.IMPORTANCE_DEFAULT
    }
}
