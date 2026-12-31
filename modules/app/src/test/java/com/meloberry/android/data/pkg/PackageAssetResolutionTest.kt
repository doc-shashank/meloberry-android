package com.meloberry.android.data.pkg

import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.ArticleLinkCardDto
import com.meloberry.android.data.model.ComponentPackageDto
import com.meloberry.android.data.model.OptionPackageDto
import com.meloberry.android.data.model.QuestionPackageDto
import com.meloberry.android.data.model.QuizPackageDto
import com.meloberry.android.data.model.SessionPackageDto
import com.meloberry.android.data.model.SidePackageDto
import com.meloberry.android.domain.logic.SessionAssetPathExtractor
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageAssetResolutionTest {

    @Test
    fun sessionAssetPathExtractor_collectsImagePathsAcrossAll18Specs() {
        val session = SessionPackageDto(
            id = "Sess_AllAssets",
            components = listOf(
                ComponentPackageDto(
                    id = "Comp_Art",
                    index = 0,
                    kind = "Article",
                    articleBlocks = listOf(
                        ArticleBlockPackageDto(
                            id = "B_Img",
                            index = 0,
                            kind = "Image",
                            imagePath = "assets/block_img.png"
                        ),
                        ArticleBlockPackageDto(
                            id = "B_Diag",
                            index = 1,
                            kind = "DiagramExplore",
                            payloadJson = """{"imagePath":"assets/diag_explore.png","hotspots":[]}"""
                        )
                    ),
                    links = listOf(
                        ArticleLinkCardDto(id = "Comp_Quiz", title = "Next", imagePath = "assets/link_card.png")
                    )
                ),
                ComponentPackageDto(
                    id = "Comp_Quiz",
                    index = 1,
                    kind = "Quiz",
                    quiz = QuizPackageDto(
                        id = "Quiz_All",
                        questions = listOf(
                            QuestionPackageDto(
                                id = "Q_Mcq",
                                index = 0,
                                questionType = "Mcq",
                                promptImagePath = "assets/mcq_prompt.png",
                                options = listOf(
                                    OptionPackageDto(0, "Opt A", imagePath = "assets/mcq_opt.png", isCorrect = true)
                                )
                            ),
                            QuestionPackageDto(
                                id = "Q_Fc",
                                index = 1,
                                questionType = "Flashcard",
                                front = SidePackageDto("Front", "assets/fc_front.png", "TextBelowImage"),
                                back = SidePackageDto("Back", "assets/fc_back.png", "TextAboveImage")
                            ),
                            QuestionPackageDto(
                                id = "Q_Fb",
                                index = 2,
                                questionType = "FillBlank",
                                payloadJson = """{"text":"The {{heart}}.","blanks":[{"index":1,"answers":["heart"]}],"imagePath":"assets/fill_blank.png"}"""
                            ),
                            QuestionPackageDto(
                                id = "Q_Ar",
                                index = 3,
                                questionType = "AssertionReason",
                                payloadJson = """{"assertion":"A","reason":"R","answer":"both-explain","scheme":"4opt","imagePath":"assets/assertion_reason.png"}"""
                            ),
                            QuestionPackageDto(
                                id = "Q_Num",
                                index = 4,
                                questionType = "Numeric",
                                payloadJson = """{"prompt":"Na+?","answer":140.0,"tolerance":5.0,"imagePath":"assets/numeric.png"}"""
                            ),
                            QuestionPackageDto(
                                id = "Q_Se",
                                index = 5,
                                questionType = "SpotError",
                                payloadJson = """{"text":"[err]","segments":[],"imagePath":"assets/spot_error.png"}"""
                            ),
                            QuestionPackageDto(
                                id = "Q_Rel",
                                index = 6,
                                questionType = "RelabelImage",
                                payloadJson = """{"imagePath":"assets/relabel.png","mode":"bank","style":"solid","boxes":[]}"""
                            ),
                            QuestionPackageDto(
                                id = "Q_Cls",
                                index = 7,
                                questionType = "Classify",
                                payloadJson = """{"buckets":[{"bucketId":1,"name":"B1"}],"items":[{"itemId":1,"bucketId":1,"text":"Item","imagePath":"assets/classify_item.png"}]}"""
                            ),
                            QuestionPackageDto(
                                id = "Q_Mat",
                                index = 8,
                                questionType = "Match",
                                payloadJson = """{"pairs":[{"pairId":1,"leftImagePath":"assets/match_left.png","rightImagePath":"assets/match_right.png"}],"distractors":[{"imagePath":"assets/match_dist.png"}]}"""
                            ),
                            QuestionPackageDto(
                                id = "Q_Mech",
                                index = 9,
                                questionType = "Mechanism",
                                payloadJson = """{"steps":[],"imagePath":"assets/mechanism.png"}"""
                            )
                        )
                    )
                )
            )
        )

        val extracted = SessionAssetPathExtractor.extractPaths(session)
        val expected = listOf(
            "assets/block_img.png",
            "assets/diag_explore.png",
            "assets/link_card.png",
            "assets/mcq_prompt.png",
            "assets/mcq_opt.png",
            "assets/fc_front.png",
            "assets/fc_back.png",
            "assets/fill_blank.png",
            "assets/assertion_reason.png",
            "assets/numeric.png",
            "assets/spot_error.png",
            "assets/relabel.png",
            "assets/classify_item.png",
            "assets/match_left.png",
            "assets/match_right.png",
            "assets/match_dist.png",
            "assets/mechanism.png"
        )
        for (path in expected) {
            assertTrue("Expected asset path '$path' to be extracted, got: $extracted", path in extracted)
        }
    }
}
