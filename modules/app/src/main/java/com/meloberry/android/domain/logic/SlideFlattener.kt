package com.meloberry.android.domain.logic

import com.meloberry.android.data.model.SessionPackageDto
import com.meloberry.android.domain.model.PlayableSlide

object SlideFlattener {
    fun flatten(session: SessionPackageDto): List<PlayableSlide> {
        val slides = mutableListOf<PlayableSlide>()
        val sortedComponents = session.components.sortedBy { it.index }

        for (comp in sortedComponents) {
            val compTitle = comp.title?.takeIf { it.isNotBlank() }
                ?: comp.quiz?.name?.takeIf { it.isNotBlank() }
                ?: comp.kind

            when (comp.kind.lowercase()) {
                "article" -> {
                    val blocks = comp.articleBlocks.sortedBy { it.index }
                    val stages = blocks.map { it.stageIndex }.distinct().sorted()
                    slides.add(
                        PlayableSlide.ArticleSlide(
                            slideIndex = slides.size,
                            componentId = comp.id,
                            title = compTitle,
                            blocks = blocks,
                            stageIndices = stages,
                            refKey = comp.refKey,
                            links = comp.links.orEmpty()
                        )
                    )
                }
                "casestudy", "case" -> {
                    val vignette = comp.articleBlocks.sortedBy { it.index }
                    val questions = comp.quiz?.questions?.sortedBy { it.index }.orEmpty()
                    slides.add(
                        PlayableSlide.CaseStudySlide(
                            slideIndex = slides.size,
                            componentId = comp.id,
                            title = compTitle,
                            vignetteBlocks = vignette,
                            questions = questions,
                            refKey = comp.refKey,
                            links = comp.links.orEmpty()
                        )
                    )
                }
                "quiz" -> {
                    val questions = comp.quiz?.questions?.sortedBy { it.index }.orEmpty()
                    for (q in questions) {
                        slides.add(
                            PlayableSlide.QuestionSlide(
                                slideIndex = slides.size,
                                componentId = comp.id,
                                componentTitle = compTitle,
                                question = q,
                                refKey = q.refKey ?: comp.refKey
                            )
                        )
                    }
                }
                else -> {
                    if (comp.articleBlocks.isNotEmpty()) {
                        val blocks = comp.articleBlocks.sortedBy { it.index }
                        slides.add(
                            PlayableSlide.ArticleSlide(
                                slideIndex = slides.size,
                                componentId = comp.id,
                                title = compTitle,
                                blocks = blocks,
                                stageIndices = blocks.map { it.stageIndex }.distinct().sorted(),
                                refKey = comp.refKey,
                                links = comp.links.orEmpty()
                            )
                        )
                    }
                    comp.quiz?.questions?.sortedBy { it.index }?.forEach { q ->
                        slides.add(
                            PlayableSlide.QuestionSlide(
                                slideIndex = slides.size,
                                componentId = comp.id,
                                componentTitle = compTitle,
                                question = q,
                                refKey = q.refKey ?: comp.refKey
                            )
                        )
                    }
                }
            }
        }

        return slides
    }
}
