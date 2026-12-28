package com.example.data

import kotlinx.coroutines.flow.Flow

class PromptTemplateRepository(private val dao: PromptTemplateDao) {
    val templates: Flow<List<PromptTemplateEntity>> = dao.observeTemplates()

    suspend fun addTemplate(title: String, content: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertTemplate(
            PromptTemplateEntity(
                title = title.trim(),
                content = content.trim(),
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun updateTemplate(existing: PromptTemplateEntity, newTitle: String, newContent: String) {
        dao.updateTemplate(
            existing.copy(
                title = newTitle.trim(),
                content = newContent.trim(),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteTemplate(id: Long) {
        dao.deleteTemplateById(id)
    }
}
