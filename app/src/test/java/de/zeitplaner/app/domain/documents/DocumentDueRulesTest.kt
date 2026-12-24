package de.zeitplaner.app.domain.documents

import de.zeitplaner.app.domain.model.DocumentStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentDueRulesTest {

    private val today = 20_000L

    @Test
    fun openStatuses_areNotClosed_andDoneOrArchivedAreClosed() {
        assertTrue(DocumentDueRules.isOpen(DocumentStatus.NEW))
        assertTrue(DocumentDueRules.isOpen(DocumentStatus.TO_DO))
        assertTrue(DocumentDueRules.isOpen(DocumentStatus.WAITING))
        assertFalse(DocumentDueRules.isOpen(DocumentStatus.DONE))
        assertFalse(DocumentDueRules.isOpen(DocumentStatus.ARCHIVED))
        assertTrue(DocumentDueRules.isClosed(DocumentStatus.DONE))
        assertTrue(DocumentDueRules.isClosed(DocumentStatus.ARCHIVED))
    }

    @Test
    fun dueToday_onlyForOpenDocumentOnExactDay() {
        assertTrue(DocumentDueRules.isDueToday(today, DocumentStatus.NEW, today))
        assertTrue(DocumentDueRules.isDueToday(today, DocumentStatus.TO_DO, today))
        assertTrue(DocumentDueRules.isDueToday(today, DocumentStatus.WAITING, today))
        assertFalse(DocumentDueRules.isDueToday(today - 1, DocumentStatus.NEW, today))
        assertFalse(DocumentDueRules.isDueToday(today + 1, DocumentStatus.NEW, today))
        assertFalse(DocumentDueRules.isDueToday(null, DocumentStatus.NEW, today))
        assertFalse(DocumentDueRules.isDueToday(today, DocumentStatus.DONE, today))
        assertFalse(DocumentDueRules.isDueToday(today, DocumentStatus.ARCHIVED, today))
    }

    @Test
    fun overdue_onlyForOpenDocumentBeforeToday() {
        assertTrue(DocumentDueRules.isOverdue(today - 1, DocumentStatus.NEW, today))
        assertTrue(DocumentDueRules.isOverdue(today - 300, DocumentStatus.WAITING, today))
        assertFalse(DocumentDueRules.isOverdue(today, DocumentStatus.NEW, today))
        assertFalse(DocumentDueRules.isOverdue(today + 1, DocumentStatus.NEW, today))
        assertFalse(DocumentDueRules.isOverdue(null, DocumentStatus.NEW, today))
        assertFalse(DocumentDueRules.isOverdue(today - 1, DocumentStatus.DONE, today))
        assertFalse(DocumentDueRules.isOverdue(today - 1, DocumentStatus.ARCHIVED, today))
    }

    @Test
    fun actionable_isDueTodayOrOverdue_forOpenDocuments() {
        assertTrue(DocumentDueRules.isActionable(today, DocumentStatus.TO_DO, today))
        assertTrue(DocumentDueRules.isActionable(today - 3, DocumentStatus.WAITING, today))
        assertFalse(DocumentDueRules.isActionable(today + 1, DocumentStatus.TO_DO, today))
        assertFalse(DocumentDueRules.isActionable(null, DocumentStatus.NEW, today))
        assertFalse(DocumentDueRules.isActionable(today, DocumentStatus.DONE, today))
        assertFalse(DocumentDueRules.isActionable(today - 2, DocumentStatus.ARCHIVED, today))
    }
}
