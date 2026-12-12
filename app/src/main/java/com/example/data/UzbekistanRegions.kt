package com.example.data

data class UzRegion(
    val name: String,
    val districts: List<String>
)

object UzbekistanRegions {
    const val FERGANA_REGION = "Fargʻona viloyati"
    const val TASHKENT_CITY = "Toshkent shahri"
    const val QUVA_DISTRICT = "Quva tumani"

    val quickRegions: List<String> = listOf(
        FERGANA_REGION,
        TASHKENT_CITY
    )

    val allRegions: List<UzRegion> = listOf(
        UzRegion(
            name = "Fargʻona viloyati",
            districts = listOf(
                "Quva tumani",
                "Fargʻona shahri",
                "Margʻilon shahri",
                "Qoʻqon shahri",
                "Quvasoy shahri",
                "Bagʻdod tumani",
                "Beshariq tumani",
                "Buvayda tumani",
                "Dangʻara tumani",
                "Fargʻona tumani",
                "Furqat tumani",
                "Oltiariq tumani",
                "Oʻzbekiston tumani",
                "Qoʻshtepa tumani",
                "Rishton tumani",
                "Soʻx tumani",
                "Toshloq tumani",
                "Uchkoʻprik tumani",
                "Yozyovon tumani"
            )
        ),
        UzRegion(
            name = "Toshkent shahri",
            districts = listOf(
                "Bektemir tumani",
                "Chilonzor tumani",
                "Mirzo Ulugʻbek tumani",
                "Mirobod tumani",
                "Olmazor tumani",
                "Sergeli tumani",
                "Shayxontohur tumani",
                "Uchtepa tumani",
                "Yakkasaroy tumani",
                "Yangihayot tumani",
                "Yashnobod tumani",
                "Yunusobod tumani"
            )
        ),
        UzRegion(
            name = "Toshkent viloyati",
            districts = listOf(
                "Nurafshon shahri",
                "Angren shahri",
                "Bekobod shahri",
                "Chirchiq shahri",
                "Olmaliq shahri",
                "Ohangaron shahri",
                "Yangiyoʻl shahri",
                "Bekobod tumani",
                "Boʻka tumani",
                "Boʻstonliq tumani",
                "Chinoz tumani",
                "Ohangaron tumani",
                "Oqqoʻrgʻon tumani",
                "Oʻrta Chirchiq tumani",
                "Parkent tumani",
                "Piskent tumani",
                "Qibray tumani",
                "Quyi Chirchiq tumani",
                "Toshkent tumani",
                "Yangiyoʻl tumani",
                "Yuqori Chirchiq tumani",
                "Zangiota tumani"
            )
        ),
        UzRegion(
            name = "Andijon viloyati",
            districts = listOf(
                "Andijon shahri",
                "Xonobod shahri",
                "Andijon tumani",
                "Asaka tumani",
                "Baliqchi tumani",
                "Boʻston tumani",
                "Buloqboshi tumani",
                "Izboskan tumani",
                "Jalaquduq tumani",
                "Marhamat tumani",
                "Oltinkoʻl tumani",
                "Paxtaobod tumani",
                "Qoʻrgʻontepa tumani",
                "Shahrixon tumani",
                "Ulugʻnor tumani",
                "Xoʻjaobod tumani"
            )
        ),
        UzRegion(
            name = "Namangan viloyati",
            districts = listOf(
                "Namangan shahri",
                "Chortoq tumani",
                "Chust tumani",
                "Kosonsoy tumani",
                "Mingbuloq tumani",
                "Namangan tumani",
                "Norin tumani",
                "Pop tumani",
                "Toʻraqoʻrgʻon tumani",
                "Uchqoʻrgʻon tumani",
                "Uychi tumani",
                "Yangiqoʻrgʻon tumani"
            )
        ),
        UzRegion(
            name = "Samarqand viloyati",
            districts = listOf(
                "Samarqand shahri",
                "Kattaqoʻrgʻon shahri",
                "Bulungʻur tumani",
                "Ishtixon tumani",
                "Jomboy tumani",
                "Kattaqoʻrgʻon tumani",
                "Narpay tumani",
                "Nurobod tumani",
                "Oqdaryo tumani",
                "Pastdargʻom tumani",
                "Paxtachi tumani",
                "Payariq tumani",
                "Qoʻshrabot tumani",
                "Samarqand tumani",
                "Toyloq tumani",
                "Urgut tumani"
            )
        ),
        UzRegion(
            name = "Buxoro viloyati",
            districts = listOf(
                "Buxoro shahri",
                "Kogon shahri",
                "Buxoro tumani",
                "Gʻijduvon tumani",
                "Jondor tumani",
                "Kogon tumani",
                "Olot tumani",
                "Peshku tumani",
                "Qorakoʻl tumani",
                "Qorovulbozor tumani",
                "Romitan tumani",
                "Shofirkon tumani",
                "Vobkent tumani"
            )
        ),
        UzRegion(
            name = "Qashqadaryo viloyati",
            districts = listOf(
                "Qarshi shahri",
                "Shahrisabz shahri",
                "Chiroqchi tumani",
                "Dehqonobod tumani",
                "Gʻuzor tumani",
                "Kasbi tumani",
                "Kitob tumani",
                "Koʻkdala tumani",
                "Koson tumani",
                "Mirishkor tumani",
                "Muborak tumani",
                "Nishon tumani",
                "Qamashi tumani",
                "Qarshi tumani",
                "Shahrisabz tumani",
                "Yakkabogʻ tumani"
            )
        ),
        UzRegion(
            name = "Surxondaryo viloyati",
            districts = listOf(
                "Termiz shahri",
                "Angor tumani",
                "Bandixon tumani",
                "Boysun tumani",
                "Denov tumani",
                "Jarqoʻrgʻon tumani",
                "Muzrabot tumani",
                "Oltinsoy tumani",
                "Qiziriq tumani",
                "Qumqoʻrgʻon tumani",
                "Sariosiyo tumani",
                "Sherobod tumani",
                "Shoʻrchi tumani",
                "Termiz tumani",
                "Uzun tumani"
            )
        ),
        UzRegion(
            name = "Xorazm viloyati",
            districts = listOf(
                "Urganch shahri",
                "Xiva shahri",
                "Bogʻot tumani",
                "Gurlan tumani",
                "Hazorasp tumani",
                "Qoʻshkoʻpir tumani",
                "Shovot tumani",
                "Tuproqqalʼa tumani",
                "Urganch tumani",
                "Xiva tumani",
                "Xonqa tumani",
                "Yangiariq tumani",
                "Yangibozor tumani"
            )
        ),
        UzRegion(
            name = "Navoiy viloyati",
            districts = listOf(
                "Navoiy shahri",
                "Zarafshon shahri",
                "Gʻozgʻon shahri",
                "Karmana tumani",
                "Konimex tumani",
                "Navbahor tumani",
                "Nurota tumani",
                "Qiziltepa tumani",
                "Tomdi tumani",
                "Uchquduq tumani",
                "Xatirchi tumani"
            )
        ),
        UzRegion(
            name = "Jizzax viloyati",
            districts = listOf(
                "Jizzax shahri",
                "Arnasoy tumani",
                "Baxmal tumani",
                "Doʻstlik tumani",
                "Forish tumani",
                "Gʻallaorol tumani",
                "Mirzachoʻl tumani",
                "Paxtakor tumani",
                "Sharof Rashidov tumani",
                "Yangiobod tumani",
                "Zafarobod tumani",
                "Zarbdor tumani",
                "Zomin tumani"
            )
        ),
        UzRegion(
            name = "Sirdaryo viloyati",
            districts = listOf(
                "Guliston shahri",
                "Shirin shahri",
                "Yangiyer shahri",
                "Boyovut tumani",
                "Guliston tumani",
                "Mirzaobod tumani",
                "Oqoltin tumani",
                "Sardoba tumani",
                "Sayxunobod tumani",
                "Sirdaryo tumani",
                "Xovos tumani"
            )
        ),
        UzRegion(
            name = "Qoraqalpogʻiston Respublikasi",
            districts = listOf(
                "Nukus shahri",
                "Amudaryo tumani",
                "Beruniy tumani",
                "Boʻzatov tumani",
                "Chimboy tumani",
                "Ellikqalʼa tumani",
                "Kegeyli tumani",
                "Moʻynoq tumani",
                "Nukus tumani",
                "Qanlikoʻl tumani",
                "Qoraoʻzak tumani",
                "Qoʻngʻirot tumani",
                "Shumanay tumani",
                "Taxiatosh shahri",
                "Taxtakoʻpir tumani",
                "Toʻrtkoʻl tumani",
                "Xoʻjayli tumani"
            )
        )
    )

    fun districtsFor(regionName: String): List<String> =
        allRegions.firstOrNull { it.name.equals(regionName.trim(), ignoreCase = true) }?.districts
            ?: emptyList()

    fun isQuvaDistrict(regionName: String, districtName: String): Boolean {
        val normReg = normalizeApostrophe(regionName)
        val normDist = normalizeApostrophe(districtName)
        return normReg.contains("farg'ona") && normDist.contains("quva") && !normDist.contains("quvasoy")
    }

    private fun normalizeApostrophe(value: String): String =
        value.trim().lowercase()
            .replace("ʻ", "'")
            .replace("‘", "'")
            .replace("’", "'")
            .replace("`", "'")
}
