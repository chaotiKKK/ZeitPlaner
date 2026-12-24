package de.zeitplaner.app.domain.documents

import de.zeitplaner.app.domain.model.DocumentStatus

/** Pure due-date rules for documents, shared by the Post list and the Today card. */
object DocumentDueRules {
    fun isClosed(status: DocumentStatus): Boolean =
        status == DocumentStatus.DONE || status == DocumentStatus.ARCHIVED

    fun isOpen(status: DocumentStatus): Boolean = !isClosed(status)

    fun isDueToday(dueDateEpochDay: Long?, status: DocumentStatus, todayEpochDay: Long): Boolean =
        isOpen(status) && dueDateEpochDay == todayEpochDay

    fun isOverdue(dueDateEpochDay: Long?, status: DocumentStatus, todayEpochDay: Long): Boolean =
        isOpen(status) && dueDateEpochDay != null && dueDateEpochDay < todayEpochDay

    /** Due today or overdue: anything open that needs attention now. */
    fun isActionable(dueDateEpochDay: Long?, status: DocumentStatus, todayEpochDay: Long): Boolean =
        isDueToday(dueDateEpochDay, status, todayEpochDay) ||
            isOverdue(dueDateEpochDay, status, todayEpochDay)
}
