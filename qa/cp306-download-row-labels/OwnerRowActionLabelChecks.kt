package com.alwansan.cinemana.composelab

fun main() {
    var checks=0
    fun expect(label:String,expected:String,actual:String) {
        check(expected==actual) { "$label expected=$expected actual=$actual" }
        checks++
    }
    val titles=listOf("مجموعة الأفلام", "أفلام 2026 / Movies", "同じタイトル", "عنوان طويل ".repeat(40), "", "   ")
    for(index in listOf(0,1,23)) for(title in titles) {
        val groupTitle=if(title.isBlank()) "مجموعة دون اسم" else title
        val itemTitle=if(title.isBlank()) "عنصر ${index+1}" else title
        expect("group $index", "إدارة المجموعة ${index+1}: $groupTitle",ownerGroupManageLabel(index,title))
        expect("item $index", "نقل العنصر ${index+1} بين المجموعات: $itemTitle",ownerItemMembershipLabel(index,title))
    }
    check(ownerGroupManageLabel(0,"مشترك")!=ownerGroupManageLabel(1,"مشترك")); checks++
    check(ownerItemMembershipLabel(0,"مشترك")!=ownerItemMembershipLabel(1,"مشترك")); checks++
    check(ownerGroupManageLabel(0,"مشترك")!=ownerItemMembershipLabel(0,"مشترك")); checks++
    check(ownerGroupManageLabel(0,"قديم")!=ownerGroupManageLabel(0,"جديد")); checks++
    check(ownerItemMembershipLabel(0,"قديم")!=ownerItemMembershipLabel(0,"جديد")); checks++
    println("CP306_ROW_ACTION_LABELS_PASS checks=$checks source_only=true android_runtime=false visual_qualified=false")
}
