package com.hilight.studio

/** Prefer the missing trigger for a second rule; additional rules get independent identities. */
internal fun nextWholeAppRule(
    pkg: String,
    label: String,
    existing: List<AppRule>,
): AppRule? {
    val used = existing.filter { it.pkg == pkg && !it.isConversationRule }.map { it.trigger }.toSet()
    val trigger = if (Trigger.NOTIFICATION in used && Trigger.FOREGROUND !in used)
        Trigger.FOREGROUND else Trigger.NOTIFICATION
    return AppRule(
        pkg = pkg, label = label, trigger = trigger, color = nextRuleColour(existing),
        stableId = java.util.UUID.randomUUID().toString(),
    )
}

/** The whole-app notification rule [pkg] already has, with or without a phrase. */
internal fun notificationAppRule(rules: List<AppRule>, pkg: String): AppRule? =
    rules.firstOrNull { it.pkg == pkg && !it.isConversationRule && it.trigger == Trigger.NOTIFICATION }

/**
 * The rule the inspector's "Add app rule" opens for [pkg]. A notification asked for it, so it is a
 * notification rule even where [nextWholeAppRule] would offer While open; an app that has one
 * already gets that rule to edit instead of a second beside it.
 */
internal fun ruleForNotification(pkg: String, label: String, existing: List<AppRule>): RuleEditorState =
    notificationAppRule(existing, pkg)?.let { RuleEditorState(it, isNew = false) }
        ?: RuleEditorState(
            AppRule(
                pkg = pkg, label = label, trigger = Trigger.NOTIFICATION, color = nextRuleColour(existing),
                stableId = java.util.UUID.randomUUID().toString(),
            ),
            isNew = true,
        )

/**
 * The order in which new rules take their colours. Green stays first, so a first rule looks as it
 * always did; after it come the colours that are easiest to tell from the ones already taken. Every
 * entry is one of [PRESET_COLORS], so the editor opens with a swatch selected and a name to read out.
 */
internal val NEW_RULE_COLOURS: List<Int> = listOf(
    0xFF00E676, 0xFF00E5FF, 0xFF7C4DFF, 0xFFFF6D00, 0xFFFF4081,
    0xFF2979FF, 0xFFFFD600, 0xFFFF1744, 0xFFFF80AB, 0xFFFFFFFF,
).map { it.toInt() }

/**
 * The colour a new rule starts with: the first of [NEW_RULE_COLOURS] no rule in [existing] shows,
 * or the least used one once all are taken. Every new rule used to start green, so two contacts or
 * five apps lit alike until each was edited. A rule that makes its own colours (random, app icon,
 * Rainbow, a per-LED preset) takes none from the list; a gradient takes both of its ends.
 */
internal fun nextRuleColour(existing: List<AppRule>): Int {
    val taken = existing.filter { it.showsOwnColour }
        .flatMap { if (it.pattern == Pattern.GRADIENT) setOf(it.color, it.effectiveLook().secondColor) else setOf(it.color) }
        .groupingBy { it }.eachCount()
    return NEW_RULE_COLOURS.minBy { taken[it] ?: 0 }
}

/** True when the rule lights in the colour it stores. */
private val AppRule.showsOwnColour: Boolean
    get() = !randomColor && !useAppColor && pattern.usesColor && pattern != Pattern.CUSTOM

/** Copies portable settings to another app while dropping notification identity tied to the source. */
internal fun copyWholeAppRule(
    source: AppRule,
    targetPkg: String,
    targetLabel: String,
): AppRule {
    require(!source.isConversationRule) { "conversation rules cannot be copied between apps" }
    return source.copy(
        stableId = java.util.UUID.randomUUID().toString(),
        pkg = targetPkg,
        label = targetLabel,
        keyword = "",
        conversationKey = null,
        conversationName = null,
        includeGroups = false,
        conversationIsGroup = false,
    )
}

/** True when saving this editor would replace a different rule at the destination identity. */
internal fun replacesExistingRule(
    existing: List<AppRule>,
    candidate: AppRule,
    openedRule: AppRule,
    isNew: Boolean,
): Boolean = existing.any { saved ->
    saved.id == candidate.id && (isNew || saved != openedRule)
}

/** Filter before choosing a winner so a nonmatching text rule cannot swallow a fallback. */
internal fun matchesRuleKeyword(rule: AppRule, info: MessageInfo): Boolean = rule.keyword.isBlank() ||
    listOf(info.title, info.text, info.sender, info.conversationTitle)
        .joinToString(" ") { it.orEmpty() }.contains(rule.keyword.trim(), ignoreCase = true)

internal fun AppRule.withStableIdentity(): AppRule = copy(stableId = id)

internal fun resolveNotificationRule(rules: List<AppRule>, info: MessageInfo): AppRule? =
    ConversationMatch.resolve(rules, info)
