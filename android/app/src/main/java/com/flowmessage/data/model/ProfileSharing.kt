package com.flowmessage.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ProfileMessageFormat(val label: String) {
    FORMATTED("Formatted"),
    PLAIN_TEXT("Plain Text")
}

enum class ProfileField(
    val label: String,
    val value: (UserProfile) -> String,
    val messageLabel: String = label
) {
    NAME("Name", UserProfile::name),
    PHONE("Phone Number", UserProfile::phone, "Phone"),
    EMAIL("Email", UserProfile::email),
    ADDRESS("Address", UserProfile::address),
    COMPANY("Company / Organization", UserProfile::company, "Company"),
    JOB_TITLE("Job Title / Profession", UserProfile::jobTitle, "Job Title"),
    WEBSITE("Website", UserProfile::website),
    SOCIAL_LINKS("Social Media Links", UserProfile::socialLinks, "Social Links"),
    ADDITIONAL_INFO("Additional Information", UserProfile::additionalInfo);

    companion object {
        val basic = setOf(NAME, PHONE, EMAIL, ADDRESS)
    }
}

fun UserProfile.sharingMessage(
    format: ProfileMessageFormat,
    fields: Set<ProfileField> = ProfileField.basic
): String = ProfileField.entries.mapNotNull { field ->
    if (field !in fields) return@mapNotNull null
    val value = field.value(this).trim().lineSequence().filter(String::isNotBlank).joinToString("\n")
    if (value.isEmpty()) return@mapNotNull null
    when (format) {
        ProfileMessageFormat.FORMATTED -> "${field.messageLabel}: $value"
        ProfileMessageFormat.PLAIN_TEXT -> value
    }
}.joinToString("\n")
