package com.offlinekit.app

import java.util.Locale

data class Lang(val tess: String, val tag: String) {
    val name: String by lazy {
        val l = Locale.forLanguageTag(tag)
        "${l.getDisplayName(Locale("ar"))} · ${l.getDisplayName(Locale.ENGLISH)}"
    }
    val ml: String get() = tag.substringBefore('-')
}

private val raw = """
ara ar,eng en,fas fa,urd ur,pus ps,heb he,fra fr,deu de,spa es,ita it,por pt,rus ru,ukr uk,tur tr,nld nl,pol pl,
ces cs,swe sv,dan da,nor no,fin fi,ell el,hun hu,ron ro,bul bg,hrv hr,srp sr,slk sk,slv sl,lit lt,lav lv,est et,
hin hi,ben bn,tam ta,tel te,mar mr,guj gu,kan kn,mal ml,pan pa,nep ne,sin si,tha th,vie vi,ind id,msa ms,jpn ja,
kor ko,chi_sim zh-CN,chi_tra zh-TW,kat ka,hye hy,amh am,swa sw,afr af,sqi sq,aze az,bel be,cat ca,isl is,mkd mk,
mlt mt,cym cy,gle ga,eus eu,glg gl,khm km,lao lo,mya my,mon mn,uzb uz,kaz kk,tgk tg,tgl tl
"""

val LANGS: List<Lang> = raw.replace("\n", "").split(",").map { it.trim().split(" ") }
    .filter { it.size == 2 }.map { Lang(it[0], it[1]) }
