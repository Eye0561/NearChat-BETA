package com.example.data.preferences

import androidx.annotation.StringRes
import com.example.R

object BorderIds {
    const val CLASSIC = "classic"
    const val EMERALD_PULSE = "emerald_pulse"
    const val CYBER_GOLD = "cyber_gold"
    const val AURORA_MESH = "aurora_mesh"
    const val CRYSTAL_HALO = "crystal_halo"
    const val DIAMOND_PRISM = "diamond_prism"
    const val QUANTUM_SINGULARITY = "quantum_singularity"
    const val SOLAR_FLARE = "solar_flare"
    const val OBSIDIAN_VOID = "obsidian_void"
    const val CELESTIAL_CROWN = "celestial_crown"
    const val CYBER_MATRIX = "cyber_matrix"

    val allIds = setOf(
        CLASSIC,
        EMERALD_PULSE,
        CYBER_GOLD,
        AURORA_MESH,
        CRYSTAL_HALO,
        DIAMOND_PRISM,
        QUANTUM_SINGULARITY,
        SOLAR_FLARE,
        OBSIDIAN_VOID,
        CELESTIAL_CROWN,
        CYBER_MATRIX,
    )

    fun sanitize(id: String?): String {
        val clean = id?.trim().orEmpty()
        return if (clean in allIds) clean else CLASSIC
    }
}

object BadgeIds {
    const val OG_PIONEER = "og_pioneer"
    const val TOP_CHAT = "top_chat"
    const val VOICE_MAESTRO = "voice_maestro"
    const val STICKER_MASTER = "sticker_master"
    const val SECURITY_EXPERT = "security_expert"
    const val DIAMOND_VIP = "diamond_vip"
    const val MASTER_ADMIN = "master_admin"

    val allIds = setOf(
        OG_PIONEER, TOP_CHAT, VOICE_MAESTRO, STICKER_MASTER, SECURITY_EXPERT, DIAMOND_VIP, MASTER_ADMIN
    )
}

data class AvatarBorderSpec(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val unlockHintRes: Int,
    val isExclusiveVip: Boolean = false,
    val isElite: Boolean = false,
)

data class BadgeSpec(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val descRes: Int,
)

data class QuestProgress(
    val voiceNotesSent: Int = 0,
    val stickersCreated: Int = 0,
    val documentsSent: Int = 0,
    val encryptedMessagesSent: Int = 0,
    val roomsJoinedOrCreated: Int = 0,
    val storiesShared: Int = 0,
    val voiceCallsCompleted: Int = 0,
)

data class QuestDefinition(
    val id: String,
    val rewardBorderId: String,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val targetCount: Int,
    val progressSelector: (QuestProgress) -> Int,
)

object AvatarBordersCatalog {
    val allBorders: List<AvatarBorderSpec> = listOf(
        AvatarBorderSpec(
            id = BorderIds.CLASSIC,
            nameRes = R.string.border_classic_name,
            unlockHintRes = R.string.border_classic_hint,
        ),
        AvatarBorderSpec(
            id = BorderIds.EMERALD_PULSE,
            nameRes = R.string.border_emerald_name,
            unlockHintRes = R.string.border_emerald_hint,
        ),
        AvatarBorderSpec(
            id = BorderIds.CYBER_GOLD,
            nameRes = R.string.border_cyber_gold_name,
            unlockHintRes = R.string.border_cyber_gold_hint,
        ),
        AvatarBorderSpec(
            id = BorderIds.AURORA_MESH,
            nameRes = R.string.border_aurora_name,
            unlockHintRes = R.string.border_aurora_hint,
        ),
        AvatarBorderSpec(
            id = BorderIds.CRYSTAL_HALO,
            nameRes = R.string.border_crystal_name,
            unlockHintRes = R.string.border_crystal_hint,
        ),
        AvatarBorderSpec(
            id = BorderIds.DIAMOND_PRISM,
            nameRes = R.string.border_diamond_name,
            unlockHintRes = R.string.border_diamond_hint,
            isExclusiveVip = true,
        ),
        AvatarBorderSpec(
            id = BorderIds.QUANTUM_SINGULARITY,
            nameRes = R.string.border_quantum_name,
            unlockHintRes = R.string.border_quantum_hint,
            isElite = true,
        ),
        AvatarBorderSpec(
            id = BorderIds.SOLAR_FLARE,
            nameRes = R.string.border_solar_name,
            unlockHintRes = R.string.border_solar_hint,
            isElite = true,
        ),
        AvatarBorderSpec(
            id = BorderIds.OBSIDIAN_VOID,
            nameRes = R.string.border_obsidian_name,
            unlockHintRes = R.string.border_obsidian_hint,
            isElite = true,
        ),
        AvatarBorderSpec(
            id = BorderIds.CELESTIAL_CROWN,
            nameRes = R.string.border_celestial_name,
            unlockHintRes = R.string.border_celestial_hint,
            isElite = true,
        ),
        AvatarBorderSpec(
            id = BorderIds.CYBER_MATRIX,
            nameRes = R.string.border_matrix_name,
            unlockHintRes = R.string.border_matrix_hint,
            isElite = true,
        ),
    )

    val allBadges: List<BadgeSpec> = listOf(
        BadgeSpec(BadgeIds.OG_PIONEER, R.string.badge_og_name, R.string.badge_og_desc),
        BadgeSpec(BadgeIds.TOP_CHAT, R.string.badge_top_chat_name, R.string.badge_top_chat_desc),
        BadgeSpec(BadgeIds.VOICE_MAESTRO, R.string.badge_voice_name, R.string.badge_voice_desc),
        BadgeSpec(BadgeIds.STICKER_MASTER, R.string.badge_sticker_name, R.string.badge_sticker_desc),
        BadgeSpec(BadgeIds.SECURITY_EXPERT, R.string.badge_security_name, R.string.badge_security_desc),
        BadgeSpec(BadgeIds.DIAMOND_VIP, R.string.badge_vip_name, R.string.badge_vip_desc),
        BadgeSpec(BadgeIds.MASTER_ADMIN, R.string.badge_admin_name, R.string.badge_admin_desc),
    )

    val allQuests: List<QuestDefinition> = listOf(
        QuestDefinition(
            id = "quest_voice_note",
            rewardBorderId = BorderIds.EMERALD_PULSE,
            titleRes = R.string.quest_voice_title,
            descRes = R.string.quest_voice_desc,
            targetCount = 1,
            progressSelector = { it.voiceNotesSent },
        ),
        QuestDefinition(
            id = "quest_sticker_maker",
            rewardBorderId = BorderIds.CYBER_GOLD,
            titleRes = R.string.quest_sticker_title,
            descRes = R.string.quest_sticker_desc,
            targetCount = 1,
            progressSelector = { it.stickersCreated },
        ),
        QuestDefinition(
            id = "quest_document_share",
            rewardBorderId = BorderIds.AURORA_MESH,
            titleRes = R.string.quest_document_title,
            descRes = R.string.quest_document_desc,
            targetCount = 1,
            progressSelector = { it.documentsSent },
        ),
        QuestDefinition(
            id = "quest_encrypted_messenger",
            rewardBorderId = BorderIds.CRYSTAL_HALO,
            titleRes = R.string.quest_encrypted_title,
            descRes = R.string.quest_encrypted_desc,
            targetCount = 10,
            progressSelector = { it.encryptedMessagesSent + it.roomsJoinedOrCreated * 2 },
        ),
        QuestDefinition(
            id = "quest_quantum",
            rewardBorderId = BorderIds.QUANTUM_SINGULARITY,
            titleRes = R.string.quest_quantum_title,
            descRes = R.string.quest_quantum_desc,
            targetCount = 50,
            progressSelector = { it.voiceNotesSent + it.stickersCreated * 2 + it.documentsSent },
        ),
        QuestDefinition(
            id = "quest_solar",
            rewardBorderId = BorderIds.SOLAR_FLARE,
            titleRes = R.string.quest_solar_title,
            descRes = R.string.quest_solar_desc,
            targetCount = 100,
            progressSelector = { it.encryptedMessagesSent },
        ),
        QuestDefinition(
            id = "quest_obsidian",
            rewardBorderId = BorderIds.OBSIDIAN_VOID,
            titleRes = R.string.quest_obsidian_title,
            descRes = R.string.quest_obsidian_desc,
            targetCount = 50,
            progressSelector = { it.roomsJoinedOrCreated * 5 + it.storiesShared },
        ),
        QuestDefinition(
            id = "quest_celestial",
            rewardBorderId = BorderIds.CELESTIAL_CROWN,
            titleRes = R.string.quest_celestial_title,
            descRes = R.string.quest_celestial_desc,
            targetCount = 200,
            progressSelector = { it.encryptedMessagesSent + it.storiesShared * 3 + it.voiceCallsCompleted * 10 },
        ),
        QuestDefinition(
            id = "quest_matrix",
            rewardBorderId = BorderIds.CYBER_MATRIX,
            titleRes = R.string.quest_matrix_title,
            descRes = R.string.quest_matrix_desc,
            targetCount = 40,
            progressSelector = { it.storiesShared },
        ),
    )

    fun borderById(id: String?): AvatarBorderSpec {
        val clean = BorderIds.sanitize(id)
        return allBorders.firstOrNull { it.id == clean } ?: allBorders.first()
    }

    fun isDiamondVipEmail(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase().orEmpty()
        return normalized == "eyediamond89@gmail.com" || normalized == "eyediamond89@gmail" ||
               normalized == "akujeramitambahjordan@gmail.com" || normalized == "akujeramitambahjordan@gmail"
    }
}

