package com.alwansan.cinemana.composelab

/** Spoken context only. Positions are page-local display ordinals, never
 * owner identities or capabilities. Keep full titles for truncated cards. */
internal fun ownerGroupManageLabel(index:Int,title:String):String =
    "إدارة المجموعة ${index+1}: ${title.ifBlank { "مجموعة دون اسم" }}"

internal fun ownerItemMembershipLabel(index:Int,title:String):String =
    "نقل العنصر ${index+1} بين المجموعات: ${title.ifBlank { "عنصر ${index+1}" }}"
