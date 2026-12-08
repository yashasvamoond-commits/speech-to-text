package com.vanilegal.app.core

/**
 * Domain anchors transcribed from the supplied Rajasthan pleadings.
 *
 * These strings are deliberately kept in authentic court Urdu-Hindi orthography. The
 * refinement prompt uses them as a spelling authority, not as content to insert unless
 * the speaker actually dictates the corresponding word.
 */
object LegalLexicon {
    val courtHeaders: List<String> = listOf(
        "न्यायालय न्यायिक मजिस्ट्रेट, भादरा",
        "न्यायालय सिविल न्यायाधीश, भादरा",
        "माननीय अपर जिला न्यायाधीश",
        "जवाब बाबत 223 BNSS",
        "जवाब दरख्वास्त अस्थाई निषेधाज्ञा अंतर्गत आदेश 39 नियम 1 व 2 सीपीसी",
        "जवाब दावा",
        "शपथ-पत्र गवाह सं.",
        "आवेदन पत्र अंतर्गत धारा 13(3A), जन्म और मृत्यु रजिस्ट्रीकरण अधिनियम, 1969",
    )

    val authenticTerms: List<String> = listOf(
        "परिवादी",
        "अभियुक्तगण",
        "अप्रार्थीगण",
        "प्रतिवादीगण",
        "प्रार्थी",
        "आवेदक",
        "गैर-आवेदकगण",
        "मिकर",
        "मनके",
        "जरिए वकील",
        "अदालत हाजा",
        "जैरकार",
        "काबिल खारिजी",
        "मजाज",
        "बिनाए मुखासमत",
        "समाअत",
        "तकमीलन",
        "इस्तदुआ",
        "दूराशय पूर्ण",
        "मय खर्चे",
        "मय विशेष हर्जाने",
        "जाति व इल्म",
        "इबारत तस्दीक",
        "सत्यापन",
        "हाल आबाद",
        "नक्शा नजरी",
        "आसा पासा",
        "खेड़ा",
        "सीव",
        "दावाधीन",
        "खरीदशुदा",
        "अंदर मियाद",
        "वाद मूल्यांकन",
        "अपूर्णीय क्षति",
        "प्रथम दृष्टया",
        "सुविधा का संतुलन",
        "प्रसंज्ञान",
        "पत्रावली",
        "मुल्जिम",
        "गलतबयानी",
        "ऐतराज",
        "आपत्ति",
        "कारित",
        "विहित विलम्ब शुल्क",
        "नैसर्गिक संरक्षक",
    )

    val citationExamples: List<String> = listOf(
        "07.02.2018",
        "28.10.2026",
        "Comp 204/2025",
        "C.S. 41/26",
        "धारा 82(1), 318(4), 61(2) BNS",
        "498ए, 406, 323, 143 आई.पी.सी.",
        "IVF",
        "Res Sub Judice",
        "BNSS",
        "CPC",
    )

    val formattingCommands: List<String> = listOf(
        "पैरा नंबर एक",
        "मद संख्या दो",
        "यह कि",
        "पूर्ण विराम",
        "अल्प विराम",
        "कॉमा",
        "नई लाइन",
        "पैरा चेंज",
        "बनाम",
        "अतः प्रार्थना है",
    )

    val commonPunctuationAnchors: List<String> = listOf(
        "पूर्ण विराम",
        "अल्प विराम",
        "कॉमा",
        "नई लाइन",
        "पैरा चेंज",
    )

    val builtInAnchors: List<String> = buildList {
        addAll(courtHeaders)
        addAll(authenticTerms)
        addAll(citationExamples)
        addAll(formattingCommands)
        addAll(listOf("भादरा", "हनुमानगढ़", "राजस्थान", "सीपीसी", "आई.पी.सी.", "बीएनएस"))
    }.distinct()

    fun parseCustomTerms(raw: String): List<String> = raw.lineSequence()
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .toList()

    fun isDictionaryValid(raw: String): Boolean {
        val terms = parseCustomTerms(raw)
        return terms.size <= 500 && terms.all { it.length <= 120 }
    }

    fun normalizeDictionary(raw: String): String = parseCustomTerms(raw).joinToString("\n")
}
