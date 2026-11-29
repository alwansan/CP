#!/usr/bin/env python3
"""Fail-closed static guard for explicit dock order and stable account identity.
This complements, never substitutes for, the actual signed Android gate.
"""
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]/"Cinemana_PATCH252_Project/app"
A="{http://schemas.android.com/apk/res/android}"
HOME=ROOT/"smali/com/shabakaty/cinemana/ui/home_activity/HomeComposeDownloads.smali"
HELPER=ROOT/"smali/com/shabakaty/downloader/nl6.smali"
MENU=ROOT/"res/menu/menu_navigation.xml"
PUBLIC=ROOT/"res/values/public.xml"

def method(text, signature):
    marker=".method "+signature+"\n"
    if text.count(marker)!=1:
        raise AssertionError("unique method "+signature)
    return text.split(marker,1)[1].split(".end method",1)[0]

def menu_rows(text):
    root=ET.fromstring(text)
    if root.tag!="menu":
        raise AssertionError("menu root")
    return [(n.attrib[A+"id"],int(n.attrib[A+"orderInCategory"]),n.attrib.get(A+"icon"),n.attrib.get(A+"checked")) for n in root.findall("item")]

def check_order(rows, added_rank):
    expected=[("@id/navigation_home",0),("@id/navigation_categories",1),("@id/navigation_search",2),("@id/navigation_profile",4)]
    if [(key,rank) for key,rank,_,_ in rows]!=expected or added_rank!=3:
        raise AssertionError("explicit rank/identity mismatch")
    if rows[-1][2]!="@drawable/ic_profile" or [row[3] for row in rows]!=["true","false","false","false"]:
        raise AssertionError("profile fallback/initial selection mismatch")
    return sorted([(k,r) for k,r,_,_ in rows]+[("runtime_downloads",added_rank)],key=lambda x:x[1])

class DockOrder(unittest.TestCase):
    def setUp(self):
        self.rows=menu_rows(MENU.read_text())
        self.install=method(HOME.read_text(),"public static install(Landroid/app/Activity;Lcom/google/android/material/bottomnavigation/BottomNavigationView;)V")

    def test_explicit_order_and_legacy_four(self):
        self.assertEqual([k for k,_ in check_order(self.rows,3)],["@id/navigation_home","@id/navigation_categories","@id/navigation_search","runtime_downloads","@id/navigation_profile"])
        # Without the private Compose route, four legacy IDs retain the same relative order.
        self.assertEqual([k for k,_,_,_ in self.rows],["@id/navigation_home","@id/navigation_categories","@id/navigation_search","@id/navigation_profile"])

    def test_runtime_add_uses_separate_order_and_same_listener(self):
        self.assertRegex(self.install,r"const/4 v3, 0x0\s+const-string v4, [^\n]+\s+(?:#[^\n]+\s+)?const/4 v5, 0x3\s+invoke-interface \{v1, v3, v2, v5, v4\}, Landroid/view/Menu;->add\(IIILjava/lang/CharSequence;\)Landroid/view/MenuItem;")
        self.assertEqual(self.install.count("Landroid/view/Menu;->add("),1)
        self.assertIn("if-eqz v0, :unavailable",self.install)
        self.assertIn("if-ge v2, v3, :unavailable",self.install)
        self.assertIn("->setOnMenuItemClickListener(",self.install)
        click=method(HOME.read_text(),"public onMenuItemClick(Landroid/view/MenuItem;)Z")
        self.assertEqual(click.count("->startActivity("),1)
        self.assertIn("const/4 v0, 0x1",click)

    def test_profile_lookup_by_id_not_index(self):
        public=ET.parse(PUBLIC).getroot()
        matches=[n.attrib["id"] for n in public.findall("public") if n.attrib.get("name")=="navigation_profile" and n.attrib.get("type")=="id"]
        self.assertEqual(matches,["0x7f0a0306"])
        text=HELPER.read_text()
        h=method(text,"public static final h(Lcom/google/android/material/bottomnavigation/BottomNavigationView;)Lcom/shabakaty/downloader/jn;")
        v=method(text,"public static final v(Lcom/google/android/material/bottomnavigation/BottomNavigationView;Ljava/lang/String;)V")
        self.assertIn("const v0, 0x7f0a0306",h)
        self.assertIn("Landroid/view/View;->findViewById(I)Landroid/view/View;",h)
        self.assertNotIn("getChildAt",h)
        self.assertIn("->h(Lcom/google/android/material/bottomnavigation/BottomNavigationView;)Lcom/shabakaty/downloader/jn;",v)
        self.assertNotIn("Landroid/view/ViewGroup;->getChildAt",v)

    def test_finalize_menu_before_attaching_profile_avatar(self):
        root=ROOT/"smali/com/shabakaty"
        base=method((root/"downloader/hx2.smali").read_text(),"public onCreate(Landroid/os/Bundle;)V")
        home=method((root/"cinemana/ui/home_activity/HomeActivity.smali").read_text(),"public onCreate(Landroid/os/Bundle;)V")
        target="HomeComposeDownloads;->install(Landroid/app/Activity;Lcom/google/android/material/bottomnavigation/BottomNavigationView;)V"
        self.assertEqual(base.count(target),1)
        self.assertNotIn(target,home)
        setup=base.index("->setOnNavigationItemReselectedListener(")
        install=base.index(target)
        avatar=base.index("check-cast v3, Lcom/facebook/drawee/view/SimpleDraweeView;")
        attach=base.index("->addView(Landroid/view/View;I)V",avatar)
        self.assertLess(setup,install)
        self.assertLess(install,avatar)
        self.assertLess(avatar,attach)
        self.assertIn("instance-of v0, p0, Lcom/shabakaty/cinemana/ui/home_activity/HomeActivity;",base[setup:install])
        self.assertIn("if-eqz v0, :cp_dock_avatar",base[setup:install])
        self.assertIn(":cp_dock_avatar",base[install:avatar])
        self.assertIn("->removeViewAt(I)V",base[attach:])

    def test_reject_original_and_duplicate_order(self):
        with self.assertRaises(AssertionError):
            check_order(self.rows,0)
        with self.assertRaises(AssertionError):
            check_order([*self.rows[:3],(self.rows[3][0],3,*self.rows[3][2:])],3)
        with self.assertRaises(AssertionError):
            check_order([*self.rows[:3],(self.rows[3][0],4,None,"false")],3)

if __name__=="__main__":
    unittest.main(verbosity=2)
