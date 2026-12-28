package de.zeitplaner.app.domain.behoerdenpost

/**
 * Verified official entry points and application templates. The catalog describes where the
 * user hands in the generated package. The app itself never uploads or submits anything.
 */
object ApplicationCatalog {

    private const val WOHNGELD_PAGE = "https://www.wiesbaden.de/vv/produkte/50/wohngeld/Wohngeld-erstmalig-beantragen"
    private const val WOHNGELD_WEITER_PAGE = "https://www.wiesbaden.de/vv/produkte/50/wohngeld/wohngeld-weiterleistung-beantragen"
    private const val WOHNGELD_ERHOEHUNG_PAGE = "https://www.wiesbaden.de/vv/produkte/50/wohngeld/wohngeld-erhoehung-beantragen"
    private const val JOBZENTER_PAGE = "https://www.wiesbaden.de/vv/produkte/50/jobcenter/Buergergeld-Leistungen-zum-Lebensunterhalt-beantragen"
    private const val BUT_PAGE = "https://www.wiesbaden.de/vv/produkte/50/jobcenter/Leistungen-fuer-Bildung-und-Teilhabe-beantragen"
    private const val BUT_URL = "https://stadtverwaltung.wiesbaden.de:8443/civ.public/start.html?oe=00.00.WI.06.50.04.21&mode=cc&cc_key=BildungundTeilhabe"
    private const val KITA_PAGE = "https://www.wiesbaden.de/vv/produkte/51/kindertagesstaetten/Beitraege-fuer-die-Kinderbetreuung-Zuschuss-beantragen"
    private const val KITA_URL = "https://stadtverwaltung.wiesbaden.de:8443/civ.public/start.html?oe=00.00.WI.06.51.02.30&mode=cc&cc_key=ZuschBeitrKiTAua"
    private const val UV_PAGE = "https://www.wiesbaden.de/vv/produkte/51/sozialdienst/Unterhaltsausfallleistungen-Unterhaltsvorschuss-beantragen"
    private const val UV_URL = "https://serviceportal.gemeinsamonline.de/Onlinedienste/FVP/FV/BASFI/Unterhaltsvorschuss/Anmeldung"
    private const val ELTERNGELD_PAGE = "https://www.wiesbaden.de/vv/produkte/extern/Elterngeld-beantragen"
    private const val ELTERNGELD_URL = "https://rp-giessen.hessen.de/versorgung-und-familie/elterngeld/onlineantrag-elterngeld"
    private const val BEWOHNERPARKEN_PAGE = "https://www.wiesbaden.de/vv/produkte/34/Bewohnerparkausweis"
    private const val BEWOHNERPARKEN_URL = "https://online-parkausweismodul.ekom21.de/parkausweismodul/wiesbaden/app/m/wiesbaden/bewohnerparkenerstantrag"
    private const val MELDEBESCHEINIGUNG_PAGE = "https://www.wiesbaden.de/vv/produkte/34/Meldebescheinigung"
    private const val MELDEBESCHEINIGUNG_URL = "https://onlineantrag.ekom21.de/olav/meldebescheinigung?mbom=6414000"
    private const val AUSLAENDER_PAGE = "https://www.wiesbaden.de/leben-wohnen/gesellschaft-soziales/migration-integration/online-services"
    private const val STANDESAMT_PAGE = "https://www.wiesbaden.de/vv/oe/07/34/Standesamt"
    private const val KIZ_URL = "https://web.arbeitsagentur.de/kiz/ui/start"
    private const val KINDERGELD_URL = "https://arbeitsagentur.de/familie-und-kinder/infos-rund-um-kindergeld/kindergeld-anspruch-hoehe-dauer/kindergeld-antrag-starten"
    private const val MJP_URL = "https://mjp.justiz.de/"
    private const val EBO_URL = "https://egvp.justiz.de/buerger_organisationen/index.php"
    private const val BUNDID_URL = "https://id.bund.de/"
    private const val HESSEN_PORTAL_URL = "https://verwaltungsportal.hessen.de/"
    private const val WIESBADEN_SERVICES_URL = "https://www.wiesbaden.de/vv/"

    private const val ADDRESS_JOBZENTER = "Sozialleistungs- und Jobcenter\nKonradinerallee 11\n65189 Wiesbaden"
    private const val ADDRESS_STANDESAMT = "Standesamt\nAltes Rathaus, Marktstraße 16\n65183 Wiesbaden"
    private const val ADDRESS_AUSLAENDER = "Ausländerbehörde\nAlcide-de-Gasperi-Straße 3\n65197 Wiesbaden"
    private const val ADDRESS_BUERGERBUERO = "Bürgerbüro\nLandeshauptstadt Wiesbaden\n65183 Wiesbaden"
    private const val ADDRESS_WOHNGELD = "Wohngeldbehörde\nKonradinerallee 11\n65189 Wiesbaden"
    private const val ADDRESS_KITA = "Amt für Soziale Arbeit – Kindertagesstätten\nKonradinerallee 11\n65189 Wiesbaden"
    private const val ADDRESS_UV = "Amt für Soziale Arbeit – Unterhaltsvorschuss\nKonradinerallee 11\n65189 Wiesbaden"
    private const val ADDRESS_ELTERNGELD = "Hessisches Amt für Versorgung und Soziales Wiesbaden\nElterngeldstelle\nMainzer Straße 35\n65185 Wiesbaden"
    private const val ADDRESS_FAMILIENKASSE = "Familienkasse der Bundesagentur für Arbeit\nZuständige Familienkasse (im Online-Dienst auswählen)"
    private const val ADDRESS_MJP = "Zuständiges Gericht / zuständige Behörde\n(Empfänger im Justizpostfach auswählen)"
    private const val ADDRESS_BEWOHNERPARKEN = "Landeshauptstadt Wiesbaden\nStraßenverkehrsbehörde\n65183 Wiesbaden"
    private const val ADDRESS_BUND = "Zuständige Behörde\n(Empfänger aus dem laufenden Verfahren)"

    val authorities: List<Authority> = listOf(
        Authority(
            id = "wiesbaden-briefkasten",
            name = "Digitaler Briefkasten Wiesbaden",
            nameEn = "Wiesbaden digital mailbox",
            category = "Wiesbaden",
            channel = ContactChannel.WIESBADEN_DIGITAL_MAILBOX,
            url = WIESBADEN_DIGITAL_MAILBOX_URL,
            address = "Landeshauptstadt Wiesbaden\nStadtverwaltung\nPostfach 3920\n65029 Wiesbaden",
            notesDe = "Zentrale Upload-Seite der Stadt Wiesbaden für viele Ämter. Amt und Bereich im Portal auswählen; dort stehen die aktuellen Dateigrenzen.",
            notesEn = "Central upload page for many Wiesbaden offices. Choose office and area in the portal; current file limits are shown there.",
        ),
        Authority(
            id = "buergerbuero",
            name = "Bürgerbüro Wiesbaden",
            nameEn = "Wiesbaden citizens' office",
            category = "Wiesbaden",
            channel = ContactChannel.WIESBADEN_DIGITAL_MAILBOX,
            url = WIESBADEN_DIGITAL_MAILBOX_URL,
            address = ADDRESS_BUERGERBUERO,
            notesDe = "Im Digitalen Briefkasten „Bürgerbüro & Standesamt“ → „Bürgerbüro“ wählen. Einzelne Leistungen haben eigene Online-Formulare.",
            notesEn = "In the digital mailbox choose “Bürgerbüro & Standesamt” → “Bürgerbüro”. Some services have their own online forms.",
        ),
        Authority(
            id = "standesamt",
            name = "Standesamt Wiesbaden",
            nameEn = "Wiesbaden registry office",
            category = "Wiesbaden",
            channel = ContactChannel.WIESBADEN_DIGITAL_MAILBOX,
            url = WIESBADEN_DIGITAL_MAILBOX_URL,
            address = ADDRESS_STANDESAMT,
            notesDe = "Im Digitalen Briefkasten „Bürgerbüro & Standesamt“ → „Standesamt“ wählen. Für Eheschließung, Geburt, Sterbefall und Namensänderung.",
            notesEn = "In the digital mailbox choose “Bürgerbüro & Standesamt” → “Standesamt”. For marriage, birth, death and name changes.",
        ),
        Authority(
            id = "auslaenderbehoerde",
            name = "Ausländerbehörde Wiesbaden",
            nameEn = "Wiesbaden immigration office",
            category = "Wiesbaden",
            channel = ContactChannel.WIESBADEN_DIGITAL_MAILBOX,
            url = WIESBADEN_DIGITAL_MAILBOX_URL,
            address = ADDRESS_AUSLAENDER,
            notesDe = "Digitaler Briefkasten für Unterlagen; viele Bescheinigungen und Anträge haben eigene Online-Dienste. Unterlagen nicht mehrfach einreichen.",
            notesEn = "Digital mailbox for documents; many certificates and applications have their own online services. Do not submit documents twice.",
        ),
        Authority(
            id = "jobcenter",
            name = "Sozialleistungs- und Jobcenter Wiesbaden",
            nameEn = "Wiesbaden social benefits and job centre",
            category = "Wiesbaden",
            channel = ContactChannel.WIESBADEN_DIGITAL_MAILBOX,
            url = WIESBADEN_DIGITAL_MAILBOX_URL,
            address = ADDRESS_JOBZENTER,
            notesDe = "Im Digitalen Briefkasten Bereich „Sozialleistungs- und Jobcenter“ wählen. Bürgergeld-Anträge haben teils eigene Online-Formulare; Veränderungsmitteilungen gibt es online.",
            notesEn = "In the digital mailbox choose “Sozialleistungs- und Jobcenter”. Some Bürgergeld applications have their own online forms; change notifications are available online.",
        ),
        Authority(
            id = "bildung-teilhabe",
            name = "Fachstelle Bildung und Teilhabe Wiesbaden",
            nameEn = "Wiesbaden education and participation office",
            category = "Wiesbaden",
            channel = ContactChannel.ONLINE_SERVICE,
            url = BUT_URL,
            address = ADDRESS_JOBZENTER,
            notesDe = "Offizieller Online-Antrag für Bildung und Teilhabe. Nachweise können zusätzlich über den Digitalen Briefkasten eingereicht werden.",
            notesEn = "Official online application for education and participation. Evidence can also be submitted via the digital mailbox.",
        ),
        Authority(
            id = "wohngeld",
            name = "Wohngeldbehörde Wiesbaden",
            nameEn = "Wiesbaden housing benefit office",
            category = "Wiesbaden",
            channel = ContactChannel.ONLINE_SERVICE,
            url = WOHNGELD_PAGE,
            address = ADDRESS_WOHNGELD,
            notesDe = "Wohngeld wird über die offiziellen Online-Anträge (Mietzuschuss/Lastenzuschuss) gestellt. Nachweise können laut Stadt auch per E-Mail, Post oder Hausbriefkasten eingereicht werden.",
            notesEn = "Housing benefit is applied for via the official online forms. Evidence can also be submitted by email, post or house letterbox according to the city.",
        ),
        Authority(
            id = "kita-zuschuss",
            name = "Amt für Soziale Arbeit – Kita-Zuschuss Wiesbaden",
            nameEn = "Wiesbaden childcare fee subsidy",
            category = "Wiesbaden",
            channel = ContactChannel.ONLINE_SERVICE,
            url = KITA_URL,
            address = ADDRESS_KITA,
            notesDe = "Offizieller Online-Antrag auf Bezuschussung der Kinderbetreuungsbeiträge. Nachweise über den Digitalen Briefkasten unter Angabe von Einrichtung, Name und Geburtsdatum des Kindes.",
            notesEn = "Official online application for childcare fee subsidies. Evidence via the digital mailbox with the facility, child's name and date of birth.",
        ),
        Authority(
            id = "unterhaltsvorschuss",
            name = "Amt für Soziale Arbeit – Unterhaltsvorschuss Wiesbaden",
            nameEn = "Wiesbaden advance maintenance payments",
            category = "Wiesbaden",
            channel = ContactChannel.ONLINE_SERVICE,
            url = UV_URL,
            address = ADDRESS_UV,
            notesDe = "Offizieller Online-Antrag auf Unterhaltsvorschuss. Unterlagen können ergänzend über den Digitalen Briefkasten eingereicht werden.",
            notesEn = "Official online application for advance maintenance payments. Documents can also be submitted via the digital mailbox.",
        ),
        Authority(
            id = "elterngeld",
            name = "Elterngeldstelle Wiesbaden (HAVS)",
            nameEn = "Wiesbaden parental allowance office",
            category = "Hessen",
            channel = ContactChannel.ONLINE_SERVICE,
            url = ELTERNGELD_URL,
            address = ADDRESS_ELTERNGELD,
            notesDe = "Elterngeld wird beim Hessischen Amt für Versorgung und Soziales beantragt; der Online-Antrag läuft über das Regierungspräsidium Gießen.",
            notesEn = "Parental allowance is applied for at the Hessian office for benefits and social affairs; the online form runs via the Regierungspräsidium Gießen.",
        ),
        Authority(
            id = "kinderzuschlag",
            name = "Familienkasse – Kinderzuschlag",
            nameEn = "Family benefits office – child supplement",
            category = "Bund",
            channel = ContactChannel.ONLINE_SERVICE,
            url = KIZ_URL,
            address = ADDRESS_FAMILIENKASSE,
            notesDe = "Kinderzuschlag online bei der Familienkasse beantragen. Mit BundID kann der Antrag direkt online übermittelt werden; sonst ausdrucken, unterschreiben und per Post senden.",
            notesEn = "Apply online for the child supplement at the family benefits office. With BundID it can be submitted directly online; otherwise print, sign and send by post.",
        ),
        Authority(
            id = "kindergeld",
            name = "Familienkasse – Kindergeld",
            nameEn = "Family benefits office – child benefit",
            category = "Bund",
            channel = ContactChannel.ONLINE_SERVICE,
            url = KINDERGELD_URL,
            address = ADDRESS_FAMILIENKASSE,
            notesDe = "Kindergeld online bei der Familienkasse beantragen. Mit BundID ist eine direkte Online-Übermittlung möglich; ohne BundID unterschrieben per Post senden.",
            notesEn = "Apply online for child benefit at the family benefits office. With BundID direct online submission is possible; without BundID send signed by post.",
        ),
        Authority(
            id = "bewohnerparken",
            name = "Bewohnerparkausweis Wiesbaden",
            nameEn = "Wiesbaden residents' parking permit",
            category = "Wiesbaden",
            channel = ContactChannel.ONLINE_SERVICE,
            url = BEWOHNERPARKEN_URL,
            address = ADDRESS_BEWOHNERPARKEN,
            notesDe = "Offizieller Online-Antrag für den Bewohnerparkausweis (Neuantrag). Voraussetzung: Hauptwohnsitz in Wiesbaden und Fahrzeug im beantragten Parkbezirk zugelassen.",
            notesEn = "Official online application for the residents' parking permit (new application). Requires main residence in Wiesbaden and a vehicle registered in the parking area.",
        ),
        Authority(
            id = "meldebescheinigung",
            name = "Bürgerbüro – Meldebescheinigung online",
            nameEn = "Citizens' office – registration certificate online",
            category = "Wiesbaden",
            channel = ContactChannel.ONLINE_SERVICE,
            url = MELDEBESCHEINIGUNG_URL,
            address = ADDRESS_BUERGERBUERO,
            notesDe = "Offizieller Online-Antrag für die einfache Meldebescheinigung. Für die elektronische Meldebescheinigung ist die BundID nötig.",
            notesEn = "Official online application for the simple registration certificate. The electronic certificate needs BundID.",
        ),
        Authority(
            id = "justiz-mjp",
            name = "Mein Justizpostfach (MJP)",
            nameEn = "Mein Justizpostfach (MJP)",
            category = "Justiz & Behörden",
            channel = ContactChannel.MEIN_JUSTIZPOSTFACH,
            url = MJP_URL,
            address = ADDRESS_MJP,
            notesDe = "Kostenloses, rechtssicheres Postfach für die Kommunikation mit Justiz und Behörden. Einrichtung und Login erfordern eine BundID mit Online-Ausweis.",
            notesEn = "Free, legally secure mailbox for communication with courts and authorities. Setup and login require a BundID with online ID.",
        ),
        Authority(
            id = "ebo",
            name = "eBO – besonderes elektronisches Bürger- und Organisationenpostfach",
            nameEn = "eBO – special electronic citizen and organisation mailbox",
            category = "Justiz & Behörden",
            channel = ContactChannel.EBO,
            url = EBO_URL,
            address = ADDRESS_MJP,
            notesDe = "Weiterer sicherer Übermittlungsweg für Justiz und Behörden; benötigt kostenpflichtige Sende-/Empfangssoftware. Kontakt: Ausländerbehörde, Gerichte, Anwälte, Notare, Steuerberater.",
            notesEn = "Another secure route for courts and authorities; requires paid sending software. Contacts: immigration office, courts, lawyers, notaries, tax advisers.",
        ),
        Authority(
            id = "bundid",
            name = "BundID-Postfach",
            nameEn = "BundID mailbox",
            category = "Bund",
            channel = ContactChannel.BUNDID_POSTFACH,
            url = BUNDID_URL,
            address = ADDRESS_BUND,
            notesDe = "Postfach für Bescheide und Rückfragen der Verwaltung. In laufenden Online-Anträgen können Nachweise und Antworten darüber übermittelt werden, wenn die Behörde es anbietet.",
            notesEn = "Mailbox for decisions and authority questions. In running online applications, evidence and replies can be sent through it if the authority offers this.",
        ),
        Authority(
            id = "wiesbaden-verwaltung",
            name = "Alle Ämter und Dienstleistungen Wiesbaden",
            nameEn = "All Wiesbaden offices and services",
            category = "Wiesbaden",
            channel = ContactChannel.OFFICIAL_WEBSITE,
            url = WIESBADEN_SERVICES_URL,
            address = "Landeshauptstadt Wiesbaden\n65183 Wiesbaden",
            notesDe = "Verzeichnis der Ämter und Dienstleistungen. Von dort zu den Online-Diensten und Kontakten der einzelnen Ämter.",
            notesEn = "Directory of offices and services, with links to online services and contacts of each office.",
        ),
        Authority(
            id = "hessen-portal",
            name = "Verwaltungsportal Hessen",
            nameEn = "Hesse administration portal",
            category = "Hessen",
            channel = ContactChannel.OFFICIAL_WEBSITE,
            url = HESSEN_PORTAL_URL,
            address = "Zuständige hessische Behörde\n(Hessen)",
            notesDe = "Suchportal für hessische Behörden und Leistungen mit Kontakten und Online-Diensten.",
            notesEn = "Search portal for Hessian authorities and services with contacts and online services.",
        ),
        Authority(
            id = "custom",
            name = "Andere Behörde / eigener Empfänger",
            nameEn = "Other authority / custom recipient",
            category = "Frei",
            channel = ContactChannel.CUSTOM,
            url = "",
            address = "",
            notesDe = "Für jede weitere amtliche Stelle: Name, Anschrift und offiziellen Link unten eintragen. ZeitPlaner sendet nicht automatisch.",
            notesEn = "For any other official recipient: enter name, address and official link below. ZeitPlaner does not send automatically.",
        ),
    )

    private val kontoauszugDocsDe = listOf(
        "Kontoauszüge der letzten 3 Monate (vollständig, alle Seiten)",
        "Einkommensnachweise (Gehalt, Renten, Krankengeld, Kindergeld, Unterhalt)",
        "Mietvertrag / Mietbescheinigung und aktuelle Nebenkosten",
        "Gültiger Personalausweis oder Reisepass",
    )
    private val kontoauszugDocsEn = listOf(
        "Bank statements for the last 3 months (complete, all pages)",
        "Proof of income (salary, pension, sick pay, child benefit, maintenance)",
        "Tenancy agreement / rent certificate and current utility costs",
        "Valid ID card or passport",
    )

    val templates: List<ApplicationTemplate> = listOf(
        ApplicationTemplate(
            id = "wohngeld-erst",
            titleDe = "Wohngeld – Erstantrag",
            titleEn = "Housing benefit – first application",
            descriptionDe = "Antrag auf Wohngeld (Mietzuschuss oder Lastenzuschuss) bei der Wohngeldbehörde Wiesbaden. Der offizielle Online-Antrag ist der bevorzugte Weg.",
            descriptionEn = "Application for housing benefit at the Wiesbaden housing benefit office. The official online form is the preferred route.",
            authorityId = "wohngeld",
            subjectDe = "Antrag auf Wohngeld (Erstantrag)",
            subjectEn = "Application for housing benefit (first application)",
            bodyDe = "hiermit beantrage ich Wohngeld als Zuschuss zu meinen Wohnkosten ab [Monat/Jahr] bei der zuständigen Wohngeldbehörde.\n\n" +
                "Bitte teilen Sie mir mit, welche Unterlagen Sie zusätzlich benötigen. Die beigefügten Kontoauszüge und Nachweise dienen als erste Grundlage; die vollständigen Angaben ergänze ich im offiziellen Antragsformular.\n\n" +
                "Für Rückfragen erreichen Sie mich unter den oben genannten Kontaktdaten. Bitte bestätigen Sie mir den Eingang.",
            bodyEn = "I hereby apply for housing benefit as a subsidy towards my housing costs from [month/year].\n\n" +
                "Please tell me which further documents you need. The attached bank statements and evidence are an initial basis; I will complete the full details in the official application form.\n\n" +
                "You can reach me under the contact details above. Please confirm receipt.",
            requiredDocumentsDe = kontoauszugDocsDe,
            requiredDocumentsEn = kontoauszugDocsEn,
            officialUrl = WOHNGELD_PAGE,
            legalNoteDe = "Der offizielle Online-Antrag ist der bevorzugte Weg; nach Angaben der Stadt können Nachweise auch per E-Mail, Post oder Briefkasten eingereicht werden. Wohngeld wird nicht rückwirkend gezahlt.",
            legalNoteEn = "The official online form is preferred; the city states evidence can also be sent by email, post or letterbox. Housing benefit is not paid retroactively.",
        ),
        ApplicationTemplate(
            id = "wohngeld-weiter",
            titleDe = "Wohngeld – Weiterleistungsantrag",
            titleEn = "Housing benefit – continuation application",
            descriptionDe = "Weiterleistung von Wohngeld für den nächsten Bewilligungszeitraum.",
            descriptionEn = "Continuation of housing benefit for the next approval period.",
            authorityId = "wohngeld",
            subjectDe = "Antrag auf Weiterleistung von Wohngeld",
            subjectEn = "Application to continue housing benefit",
            bodyDe = "hiermit beantrage ich die Weiterleistung meines Wohngeldes für den nächsten Bewilligungszeitraum.\n\n" +
                "Die erforderlichen Nachweise und Kontoauszüge lege ich bei. Bitte teilen Sie mir mit, ob noch weitere Unterlagen oder ein gesondertes Formular nötig sind.\n\n" +
                "Für Rückfragen erreichen Sie mich unter den oben genannten Kontaktdaten.",
            bodyEn = "I hereby apply to continue my housing benefit for the next approval period.\n\n" +
                "I enclose the required evidence and bank statements. Please tell me if further documents or a separate form are needed.\n\n" +
                "You can reach me under the contact details above.",
            requiredDocumentsDe = kontoauszugDocsDe,
            requiredDocumentsEn = kontoauszugDocsEn,
            officialUrl = WOHNGELD_WEITER_PAGE,
            legalNoteDe = "Bitte den Antrag rechtzeitig vor Ablauf des Bewilligungszeitraums stellen; der offizielle Online-Antrag ist der bevorzugte Weg.",
            legalNoteEn = "Submit in time before the approval period ends; the official online form is the preferred route.",
        ),
        ApplicationTemplate(
            id = "wohngeld-erhoehung",
            titleDe = "Wohngeld – Erhöhungsantrag",
            titleEn = "Housing benefit – increase application",
            descriptionDe = "Erhöhung des Wohngeldes, wenn sich Einkommen, Miete oder Haushaltsgröße geändert haben.",
            descriptionEn = "Increase of housing benefit if income, rent or household size changed.",
            authorityId = "wohngeld",
            subjectDe = "Antrag auf Erhöhung des Wohngeldes",
            subjectEn = "Application to increase housing benefit",
            bodyDe = "hiermit beantrage ich die Erhöhung meines Wohngeldes ab [Monat/Jahr].\n\n" +
                "Grund der Änderung: [z. B. Einkommen verringert / Miete erhöht / Haushaltsmitglied hinzugekommen]. Die Nachweise und Kontoauszüge lege ich bei.\n\n" +
                "Bitte teilen Sie mir mit, ab wann die Erhöhung berücksichtigt werden kann, und ob weitere Unterlagen nötig sind.",
            bodyEn = "I hereby apply to increase my housing benefit from [month/year].\n\n" +
                "Reason for the change: [e.g. income decreased / rent increased / household member added]. I enclose evidence and bank statements.\n\n" +
                "Please tell me when the increase can take effect and whether more documents are needed.",
            requiredDocumentsDe = kontoauszugDocsDe,
            requiredDocumentsEn = kontoauszugDocsEn,
            officialUrl = WOHNGELD_ERHOEHUNG_PAGE,
            legalNoteDe = "Die Erhöhung erfolgt in der Regel ab Antragstellung, nicht rückwirkend. Der offizielle Online-Antrag ist der bevorzugte Weg.",
            legalNoteEn = "The increase usually applies from the application date, not retroactively. The official online form is preferred.",
        ),
        ApplicationTemplate(
            id = "buergergeld-neu",
            titleDe = "Bürgergeld – Neuantrag",
            titleEn = "Citizen's income – new application",
            descriptionDe = "Antrag auf Bürgergeld / Grundsicherungsgeld beim Kommunalen Jobcenter Wiesbaden.",
            descriptionEn = "Application for citizen's income at the Wiesbaden job centre.",
            authorityId = "jobcenter",
            subjectDe = "Antrag auf Bürgergeld (Neuantrag)",
            subjectEn = "Application for citizen's income (new application)",
            bodyDe = "hiermit beantrage ich Leistungen zur Sicherung des Lebensunterhalts nach dem SGB II (Bürgergeld) beim Kommunalen Jobcenter Wiesbaden.\n\n" +
                "Ich bitte um Prüfung meines Anspruchs und um Zusendung der erforderlichen Antragsunterlagen, falls das Online-Formular nicht genutzt werden kann. Die beigefügten Kontoauszüge und Nachweise dienen als erste Grundlage.\n\n" +
                "Ich bin damit einverstanden, dass Sie mich über die angegebenen Kontaktdaten erreichen. Bitte bestätigen Sie mir den Eingang.",
            bodyEn = "I hereby apply for subsistence benefits under SGB II (citizen's income) at the Wiesbaden job centre.\n\n" +
                "Please check my eligibility and send the required forms if the online form cannot be used. The attached bank statements and evidence are an initial basis.\n\n" +
                "Please confirm receipt and contact me using the details above.",
            requiredDocumentsDe = listOf(
                "Kontoauszüge der letzten 3 Monate (alle Seiten)",
                "Gültiger Personalausweis / Aufenthaltstitel",
                "Einkommensnachweise und Nachweise zu Vermögen",
                "Mietvertrag, Mietbescheinigung und Heizkostenabrechnung",
                "Nachweise zu Unterhalt, Kindergeld, Kinderzuschlag oder Unterhaltsvorschuss",
            ),
            requiredDocumentsEn = listOf(
                "Bank statements for the last 3 months (all pages)",
                "Valid ID card / residence permit",
                "Proof of income and assets",
                "Tenancy agreement, rent certificate and heating bill",
                "Evidence of maintenance, child benefit, child supplement or advance maintenance",
            ),
            legalNoteDe = "Der Antrag kann auch über den Digitalen Briefkasten oder die offiziellen Online-Formulare gestellt werden. Nicht doppelt einreichen; Bürgergeld wirkt nicht rückwirkend über den Antragsmonat hinaus.",
            legalNoteEn = "The application can also be made via the digital mailbox or official online forms. Do not submit twice; citizen's income is not paid retroactively beyond the application month.",
        ),
        ApplicationTemplate(
            id = "buergergeld-weiter",
            titleDe = "Bürgergeld – Weiterbewilligung",
            titleEn = "Citizen's income – continuation",
            descriptionDe = "Weiterbewilligungsantrag beim Kommunalen Jobcenter Wiesbaden.",
            descriptionEn = "Continuation application at the Wiesbaden job centre.",
            authorityId = "jobcenter",
            subjectDe = "Antrag auf Weiterbewilligung von Bürgergeld",
            subjectEn = "Application to continue citizen's income",
            bodyDe = "hiermit beantrage ich die Weiterbewilligung meiner Leistungen nach dem SGB II (Bürgergeld) für den kommenden Bewilligungszeitraum.\n\n" +
                "Die erforderlichen Nachweise und Kontoauszüge lege ich bei. Bitte teilen Sie mir rechtzeitig mit, falls weitere Unterlagen oder das offizielle Weiterbewilligungsformular benötigt werden.",
            bodyEn = "I hereby apply to continue my benefits under SGB II (citizen's income) for the coming approval period.\n\n" +
                "I enclose the required evidence and bank statements. Please tell me in time if further documents or the official continuation form are needed.",
            requiredDocumentsDe = kontoauszugDocsDe,
            requiredDocumentsEn = kontoauszugDocsEn,
            legalNoteDe = "Rechtzeitig vor Ablauf des Bewilligungszeitraums stellen, damit die Leistung ohne Unterbrechung weiterläuft.",
            legalNoteEn = "Submit in time before the approval period ends so payments continue without a gap.",
        ),
        ApplicationTemplate(
            id = "bildung-teilhabe",
            titleDe = "Bildung und Teilhabe – Antrag",
            titleEn = "Education and participation – application",
            descriptionDe = "Leistungen für Mittagsverpflegung, Ausflüge, Lernförderung, Kultur, Sport, Schulbedarf und Schülerbeförderung.",
            descriptionEn = "Benefits for school meals, trips, tutoring, culture, sport, school supplies and pupil transport.",
            authorityId = "bildung-teilhabe",
            subjectDe = "Antrag auf Leistungen für Bildung und Teilhabe",
            subjectEn = "Application for education and participation benefits",
            bodyDe = "hiermit beantrage ich Leistungen für Bildung und Teilhabe für mein Kind / meine Kinder.\n\n" +
                "Kind(er): [Name und Geburtsdatum]\nEinrichtung / Schule: [Name und Anschrift]\nGewünschte Leistung: [z. B. Mittagsverpflegung, Schulbedarf, Lernförderung, Ausflug]\n\n" +
                "Bitte teilen Sie mir mit, welche Nachweise Sie zusätzlich benötigen. Die Kontoauszüge und Einkommensnachweise liegen bei.",
            bodyEn = "I hereby apply for education and participation benefits for my child / children.\n\n" +
                "Child(ren): [name and date of birth]\nFacility / school: [name and address]\nBenefit requested: [e.g. school meals, school supplies, tutoring, trip]\n\n" +
                "Please tell me which documents you need. Bank statements and proof of income are attached.",
            requiredDocumentsDe = listOf(
                "Kontoauszüge der letzten 3 Monate",
                "Einkommensnachweise bzw. Leistungsbescheid (Bürgergeld, Wohngeld, Kinderzuschlag, Sozialhilfe)",
                "Nachweis über die Schule / Kita und die Teilnahme an der Maßnahme",
            ),
            requiredDocumentsEn = listOf(
                "Bank statements for the last 3 months",
                "Proof of income or benefit decision (citizen's income, housing benefit, child supplement, social assistance)",
                "Proof of school / daycare and participation in the activity",
            ),
            officialUrl = BUT_URL,
            legalNoteDe = "Der Online-Antrag ist der direkte Weg; Nachweise können auch per Digitalem Briefkasten, E-Mail, Post oder Fax eingereicht werden.",
            legalNoteEn = "The online form is the direct route; evidence can also be sent via digital mailbox, email, post or fax.",
        ),
        ApplicationTemplate(
            id = "kita-zuschuss",
            titleDe = "Kita-Zuschuss – Antrag",
            titleEn = "Childcare subsidy – application",
            descriptionDe = "Zuschuss zu Betreuungsbeiträgen und Verpflegungsgeld in Wiesbaden.",
            descriptionEn = "Subsidy for childcare fees and meals in Wiesbaden.",
            authorityId = "kita-zuschuss",
            subjectDe = "Antrag auf Zuschuss zu den Kinderbetreuungsbeiträgen",
            subjectEn = "Application for a childcare fee subsidy",
            bodyDe = "hiermit beantrage ich einen Zuschuss zu den Betreuungsbeiträgen für mein Kind.\n\n" +
                "Kind: [Name und Geburtsdatum]\nEinrichtung: [Name der Kita / Tagespflege]\nBetreuungsumfang: [z. B. 35 Stunden/Woche]\n\n" +
                "Die Kontoauszüge und Einkommensnachweise lege ich bei. Bitte teilen Sie mir mit, welche weiteren Unterlagen Sie benötigen.",
            bodyEn = "I hereby apply for a subsidy towards childcare fees for my child.\n\n" +
                "Child: [name and date of birth]\nFacility: [daycare / childminder]\nHours: [e.g. 35 hours/week]\n\n" +
                "I enclose bank statements and proof of income. Please tell me which further documents you need.",
            requiredDocumentsDe = kontoauszugDocsDe,
            requiredDocumentsEn = kontoauszugDocsEn,
            officialUrl = KITA_URL,
            legalNoteDe = "Der offizielle Online-Antrag ist der direkte Weg; Nachweise können über den Digitalen Briefkasten unter Angabe der Einrichtung, des Namens und Geburtsdatums des Kindes nachgereicht werden.",
            legalNoteEn = "The official online form is the direct route; evidence can be sent via the digital mailbox with facility, child's name and date of birth.",
        ),
        ApplicationTemplate(
            id = "unterhaltsvorschuss",
            titleDe = "Unterhaltsvorschuss – Antrag",
            titleEn = "Advance maintenance – application",
            descriptionDe = "Unterhaltsvorschuss oder Unterhaltsausfallleistung beim Amt für Soziale Arbeit Wiesbaden.",
            descriptionEn = "Advance maintenance payment from the Wiesbaden social services office.",
            authorityId = "unterhaltsvorschuss",
            subjectDe = "Antrag auf Unterhaltsvorschuss",
            subjectEn = "Application for advance maintenance payments",
            bodyDe = "hiermit beantrage ich Unterhaltsvorschuss / Unterhaltsausfallleistungen für mein Kind.\n\n" +
                "Kind: [Name und Geburtsdatum]\nWeiterer Elternteil: [Name, Anschrift, falls bekannt]\nGrund: [z. B. Unterhalt wird nicht oder unvollständig gezahlt]\n\n" +
                "Die Kontoauszüge und Nachweise lege ich bei. Bitte teilen Sie mir mit, welche Unterlagen Sie noch benötigen.",
            bodyEn = "I hereby apply for advance maintenance payments for my child.\n\n" +
                "Child: [name and date of birth]\nOther parent: [name and address, if known]\nReason: [e.g. maintenance is not paid or incomplete]\n\n" +
                "I enclose bank statements and evidence. Please tell me which documents you need.",
            requiredDocumentsDe = listOf(
                "Kontoauszüge der letzten 3 Monate",
                "Geburtsurkunde des Kindes",
                "Nachweis über den alleinigen Aufenthaltsort / Alleinerziehung",
                "Nachweise über Unterhaltszahlungen oder Nichtzahlung",
            ),
            requiredDocumentsEn = listOf(
                "Bank statements for the last 3 months",
                "Child's birth certificate",
                "Proof of the child's sole residence / single-parent status",
                "Evidence of maintenance payments or non-payment",
            ),
            officialUrl = UV_URL,
            legalNoteDe = "Der offizielle Online-Antrag ist der direkte Weg. Unterlagen können ergänzend über den Digitalen Briefkasten eingereicht werden.",
            legalNoteEn = "The official online form is the direct route. Documents can also be sent via the digital mailbox.",
        ),
        ApplicationTemplate(
            id = "elterngeld",
            titleDe = "Elterngeld – Antrag",
            titleEn = "Parental allowance – application",
            descriptionDe = "Elterngeld beim Hessischen Amt für Versorgung und Soziales Wiesbaden.",
            descriptionEn = "Parental allowance at the Hessian office in Wiesbaden.",
            authorityId = "elterngeld",
            subjectDe = "Antrag auf Elterngeld",
            subjectEn = "Application for parental allowance",
            bodyDe = "hiermit beantrage ich Elterngeld für mein Kind.\n\n" +
                "Kind: [Name und Geburtsdatum]\nZeitraum: [z. B. 1. bis 12. Lebensmonat]\nVariante: [Basiselterngeld / Elterngeld Plus / Partnerschaftsbonus]\n\n" +
                "Die Einkommensnachweise und Kontoauszüge lege ich bei. Bitte teilen Sie mir mit, ob der Online-Antrag oder weitere Unterlagen nötig sind.",
            bodyEn = "I hereby apply for parental allowance for my child.\n\n" +
                "Child: [name and date of birth]\nPeriod: [e.g. months 1 to 12]\nType: [basic parental allowance / parental allowance plus / partnership bonus]\n\n" +
                "I enclose proof of income and bank statements. Please tell me if the online form or further documents are needed.",
            requiredDocumentsDe = listOf(
                "Kontoauszüge der letzten 3 Monate vor der Geburt bzw. vor dem Antragsmonat",
                "Einkommensnachweise beider Elternteile",
                "Geburtsurkunde / Geburtsbescheinigung",
                "Nachweis über den Mutterschutz",
            ),
            requiredDocumentsEn = listOf(
                "Bank statements for the last 3 months before birth or before the application month",
                "Proof of income of both parents",
                "Birth certificate / birth notification",
                "Proof of maternity protection",
            ),
            officialUrl = ELTERNGELD_URL,
            legalNoteDe = "Die Elterngeldstelle ist das Hessische Amt für Versorgung und Soziales; der Online-Antrag läuft über das Regierungspräsidium Gießen.",
            legalNoteEn = "The parental allowance office is the Hessian office for benefits and social affairs; the online form runs via Regierungspräsidium Gießen.",
        ),
        ApplicationTemplate(
            id = "kinderzuschlag",
            titleDe = "Kinderzuschlag – Antrag",
            titleEn = "Child supplement – application",
            descriptionDe = "Kinderzuschlag bei der Familienkasse für Familien mit kleinem Einkommen.",
            descriptionEn = "Child supplement at the family benefits office for families with low income.",
            authorityId = "kinderzuschlag",
            subjectDe = "Antrag auf Kinderzuschlag",
            subjectEn = "Application for child supplement",
            bodyDe = "hiermit beantrage ich Kinderzuschlag für mein Kind / meine Kinder bei der zuständigen Familienkasse.\n\n" +
                "Kinder: [Name und Geburtsdatum]\nEinkommen und Wohnkosten: siehe beigefügte Nachweise.\n\n" +
                "Bitte teilen Sie mir mit, welche Unterlagen zusätzlich erforderlich sind. Die Kontoauszüge liegen bei.",
            bodyEn = "I hereby apply for the child supplement for my child / children at the responsible family benefits office.\n\n" +
                "Children: [name and date of birth]\nIncome and housing costs: see attached evidence.\n\n" +
                "Please tell me which further documents are needed. Bank statements are attached.",
            requiredDocumentsDe = kontoauszugDocsDe,
            requiredDocumentsEn = kontoauszugDocsEn,
            officialUrl = KIZ_URL,
            legalNoteDe = "Der offizielle Online-Antrag ist der bevorzugte Weg. Mit BundID kann er direkt online übermittelt werden; sonst ausdrucken und unterschrieben per Post senden. Keine rückwirkende Zahlung.",
            legalNoteEn = "The official online form is preferred. With BundID it can be submitted directly online; otherwise print, sign and send by post. No retroactive payment.",
        ),
        ApplicationTemplate(
            id = "kindergeld",
            titleDe = "Kindergeld – Antrag",
            titleEn = "Child benefit – application",
            descriptionDe = "Kindergeld bei der Familienkasse beantragen.",
            descriptionEn = "Apply for child benefit at the family benefits office.",
            authorityId = "kindergeld",
            subjectDe = "Antrag auf Kindergeld",
            subjectEn = "Application for child benefit",
            bodyDe = "hiermit beantrage ich Kindergeld für mein Kind.\n\n" +
                "Kind: [Name und Geburtsdatum]\nStaatsangehörigkeit / Aufenthalt: [bitte ergänzen]\n\n" +
                "Die erforderlichen Nachweise lege ich bei. Bitte teilen Sie mir mit, ob der Online-Antrag oder weitere Unterlagen nötig sind.",
            bodyEn = "I hereby apply for child benefit for my child.\n\n" +
                "Child: [name and date of birth]\nNationality / residence: [please add]\n\n" +
                "I enclose the required documents. Please tell me if the online form or further documents are needed.",
            requiredDocumentsDe = listOf(
                "Geburtsurkunde des Kindes",
                "Nachweis über Wohnsitz / Aufenthalt",
                "Steuerliche Identifikationsnummer(n)",
            ),
            requiredDocumentsEn = listOf(
                "Child's birth certificate",
                "Proof of residence",
                "Tax identification number(s)",
            ),
            officialUrl = KINDERGELD_URL,
            legalNoteDe = "Der offizielle Online-Antrag ist der bevorzugte Weg. Mit BundID ist eine direkte Übermittlung möglich; ohne BundID muss der Antrag unterschrieben per Post gesendet werden.",
            legalNoteEn = "The official online form is preferred. With BundID direct submission is possible; without BundID the application must be signed and sent by post.",
        ),
        ApplicationTemplate(
            id = "bewohnerparken",
            titleDe = "Bewohnerparkausweis – Antrag",
            titleEn = "Residents' parking permit – application",
            descriptionDe = "Neuantrag für einen Bewohnerparkausweis in Wiesbaden.",
            descriptionEn = "New application for a residents' parking permit in Wiesbaden.",
            authorityId = "bewohnerparken",
            subjectDe = "Antrag auf einen Bewohnerparkausweis",
            subjectEn = "Application for a residents' parking permit",
            bodyDe = "hiermit beantrage ich einen Bewohnerparkausweis für mein Fahrzeug.\n\n" +
                "Fahrzeug: [Marke, Kennzeichen]\nHauptwohnsitz: [Anschrift in Wiesbaden]\nParkgebiet: [falls bekannt]\n\n" +
                "Die erforderlichen Nachweise lege ich bei. Bitte teilen Sie mir mit, welche Unterlagen noch fehlen.",
            bodyEn = "I hereby apply for a residents' parking permit for my vehicle.\n\n" +
                "Vehicle: [make, registration number]\nMain residence: [address in Wiesbaden]\nParking area: [if known]\n\n" +
                "I enclose the required documents. Please tell me which documents are missing.",
            requiredDocumentsDe = listOf(
                "Zulassungsbescheinigung Teil I (Fahrzeugschein)",
                "Gültiger Personalausweis / Reisepass",
                "Aktuelle Meldebescheinigung (Hauptwohnsitz Wiesbaden)",
            ),
            requiredDocumentsEn = listOf(
                "Vehicle registration certificate part I",
                "Valid ID card / passport",
                "Current registration certificate (main residence Wiesbaden)",
            ),
            officialUrl = BEWOHNERPARKEN_URL,
            legalNoteDe = "Der offizielle Online-Antrag ist der direkte Weg. Voraussetzung: amtlicher Hauptwohnsitz im Parkgebiet und Fahrzeug auf die antragstellende Person zugelassen.",
            legalNoteEn = "The official online form is the direct route. Requirements: registered main residence in the parking area and vehicle registered to the applicant.",
        ),
        ApplicationTemplate(
            id = "meldebescheinigung",
            titleDe = "Meldebescheinigung – Antrag",
            titleEn = "Registration certificate – application",
            descriptionDe = "Einfache Meldebescheinigung beim Bürgerbüro Wiesbaden online beantragen.",
            descriptionEn = "Apply online for a simple registration certificate in Wiesbaden.",
            authorityId = "meldebescheinigung",
            subjectDe = "Antrag auf eine einfache Meldebescheinigung",
            subjectEn = "Application for a simple registration certificate",
            bodyDe = "hiermit beantrage ich eine einfache Meldebescheinigung.\n\n" +
                "Verwendungszweck: [bitte angeben]\nGewünschte Zustellung: [Post / digital, falls verfügbar]\n\n" +
                "Bitte teilen Sie mir mit, welche Gebühren anfallen und ob weitere Unterlagen nötig sind.",
            bodyEn = "I hereby apply for a simple registration certificate.\n\n" +
                "Purpose: [please specify]\nPreferred delivery: [post / digital if available]\n\n" +
                "Please tell me the fee and whether further documents are needed.",
            requiredDocumentsDe = listOf("Gültiger Personalausweis oder Reisepass (im Online-Dienst ggf. Online-Ausweis)"),
            requiredDocumentsEn = listOf("Valid ID card or passport (online ID in the online service if required)"),
            officialUrl = MELDEBESCHEINIGUNG_URL,
            legalNoteDe = "Der offizielle Online-Antrag ist der direkte Weg. Die elektronische Meldebescheinigung erfordert eine BundID mit Online-Ausweis.",
            legalNoteEn = "The official online form is the direct route. The electronic registration certificate requires a BundID with online ID.",
        ),
        ApplicationTemplate(
            id = "auslaenderbehoerde",
            titleDe = "Ausländerbehörde – Antrag / Unterlagen",
            titleEn = "Immigration office – application / documents",
            descriptionDe = "Antrag oder fehlende Unterlagen an die Ausländerbehörde Wiesbaden übermitteln.",
            descriptionEn = "Send an application or missing documents to the Wiesbaden immigration office.",
            authorityId = "auslaenderbehoerde",
            subjectDe = "Antrag / Unterlagen an die Ausländerbehörde Wiesbaden",
            subjectEn = "Application / documents for the Wiesbaden immigration office",
            bodyDe = "hiermit reiche ich meinen Antrag bzw. meine fehlenden Unterlagen bei der Ausländerbehörde Wiesbaden ein.\n\n" +
                "Anliegen / Aktenzeichen: [bitte angeben]\nAufenthaltstitel / Vorgang: [bitte angeben]\n\n" +
                "Die Kontoauszüge und erforderlichen Nachweise lege ich bei. Bitte bestätigen Sie mir den Eingang und teilen Sie mir mit, falls weitere Unterlagen nötig sind.",
            bodyEn = "I hereby submit my application or missing documents to the Wiesbaden immigration office.\n\n" +
                "Concern / reference: [please specify]\nResidence title / case: [please specify]\n\n" +
                "I enclose bank statements and required evidence. Please confirm receipt and tell me if further documents are needed.",
            requiredDocumentsDe = listOf(
                "Kontoauszüge der letzten 3 Monate (je nach Anliegen)",
                "Gültiger Personalausweis / Reisepass",
                "Aufenthaltstitel / bisherige Bescheide",
                "Einkommens- oder Ausbildungsnachweise",
            ),
            requiredDocumentsEn = listOf(
                "Bank statements for the last 3 months (depending on the matter)",
                "Valid ID card / passport",
                "Residence title / previous decisions",
                "Proof of income or training",
            ),
            legalNoteDe = "Bitte Unterlagen nicht mehrfach über verschiedene Wege einreichen. Für viele Anliegen gibt es eigene Online-Dienste der Ausländerbehörde; Fristen vorab prüfen.",
            legalNoteEn = "Do not submit documents twice through different channels. Many matters have their own online services; check deadlines first.",
        ),
        ApplicationTemplate(
            id = "standesamt",
            titleDe = "Standesamt – Unterlagen / Anliegen",
            titleEn = "Registry office – documents / request",
            descriptionDe = "Unterlagen oder Anliegen an das Standesamt Wiesbaden übermitteln.",
            descriptionEn = "Send documents or a request to the Wiesbaden registry office.",
            authorityId = "standesamt",
            subjectDe = "Unterlagen / Anliegen an das Standesamt Wiesbaden",
            subjectEn = "Documents / request for the Wiesbaden registry office",
            bodyDe = "hiermit reiche ich Unterlagen beim Standesamt Wiesbaden ein.\n\n" +
                "Anliegen: [z. B. Eheschließung, Geburt, Sterbefall, Namensänderung]\nAktenzeichen / Termin: [bitte angeben]\n\n" +
                "Die erforderlichen Nachweise lege ich bei. Bitte teilen Sie mir mit, welche Unterlagen noch fehlen.",
            bodyEn = "I hereby submit documents to the Wiesbaden registry office.\n\n" +
                "Request: [e.g. marriage, birth, death, name change]\nReference / appointment: [please specify]\n\n" +
                "I enclose the required evidence. Please tell me which documents are missing.",
            requiredDocumentsDe = listOf(
                "Gültiger Personalausweis / Reisepass",
                "Urkunden und Nachweise zum Anliegen (z. B. Geburtsurkunden, Ehefähigkeitszeugnis)",
                "Kontoauszüge nur, wenn die Behörde sie ausdrücklich anfordert",
            ),
            requiredDocumentsEn = listOf(
                "Valid ID card / passport",
                "Certificates and evidence for the matter (e.g. birth certificates)",
                "Bank statements only if the authority explicitly asks for them",
            ),
            legalNoteDe = "Im Digitalen Briefkasten „Bürgerbüro & Standesamt“ → „Standesamt“ wählen. Kontoauszüge nur beifügen, wenn sie für das Anliegen verlangt werden.",
            legalNoteEn = "In the digital mailbox choose “Bürgerbüro & Standesamt” → “Standesamt”. Add bank statements only if requested for the matter.",
        ),
        ApplicationTemplate(
            id = "mjp-schriftsatz",
            titleDe = "Justiz / Behörden – Schriftsatz über MJP",
            titleEn = "Court / authority – document via MJP",
            descriptionDe = "Schriftsatz oder Antrag für Mein Justizpostfach (Gerichte, Behörden, Anwälte, Notare) erstellen.",
            descriptionEn = "Create a document or application for Mein Justizpostfach (courts, authorities, lawyers, notaries).",
            authorityId = "justiz-mjp",
            subjectDe = "Schriftsatz / Antrag",
            subjectEn = "Document / application",
            bodyDe = "hiermit reiche ich meinen Schriftsatz / Antrag ein.\n\n" +
                "Aktenzeichen: [bitte angeben]\nAnliegen: [bitte ausführen]\n\n" +
                "Begründung und Anträge: [bitte ergänzen]. Die genannten Anlagen lege ich bei.\n\n" +
                "Ich bitte um Bestätigung des Eingangs und um Mitteilung des weiteren Verfahrens.",
            bodyEn = "I hereby submit my document / application.\n\n" +
                "Case reference: [please specify]\nMatter: [please describe]\n\n" +
                "Grounds and requests: [please add]. I enclose the listed attachments.\n\n" +
                "Please confirm receipt and tell me the next steps.",
            requiredDocumentsDe = listOf("Anlagen laut Schriftsatz", "Kontoauszüge nur, wenn sie für das Verfahren relevant sind"),
            requiredDocumentsEn = listOf("Attachments listed in the document", "Bank statements only if relevant to the procedure"),
            legalNoteDe = "Mein Justizpostfach erfordert eine BundID mit Online-Ausweis. Für Fristen und formelle Anforderungen gelten die Regeln des jeweiligen Verfahrens; im Zweifel anwaltliche Hilfe holen.",
            legalNoteEn = "Mein Justizpostfach requires a BundID with online ID. Deadlines and formal requirements follow the rules of the procedure; seek legal advice if unsure.",
        ),
        ApplicationTemplate(
            id = "allgemein",
            titleDe = "Allgemeines Antragsschreiben / sonstiges Anliegen",
            titleEn = "General application letter / other request",
            descriptionDe = "Für jede andere Behörde oder jeden anderen amtlichen Empfänger. Name, Anschrift und offiziellen Link unten eintragen.",
            descriptionEn = "For any other authority or official recipient. Enter name, address and official link below.",
            authorityId = "custom",
            subjectDe = "Antrag / Anliegen",
            subjectEn = "Application / request",
            bodyDe = "hiermit wende ich mich an Sie mit folgendem Anliegen:\n\n" +
                "[Beschreibe hier dein Anliegen, deinen Antrag oder deine Frage möglichst genau.]\n\n" +
                "Die beigefügten Nachweise und Kontoauszüge dienen zur Prüfung. Bitte teilen Sie mir mit, welche weiteren Unterlagen oder Formulare Sie benötigen, und bestätigen Sie mir den Eingang.",
            bodyEn = "I am writing to you with the following request:\n\n" +
                "[Describe your request or question as precisely as possible.]\n\n" +
                "The attached evidence and bank statements support the request. Please tell me which further documents or forms you need and confirm receipt.",
            requiredDocumentsDe = listOf("Nachweise zum Anliegen", "Kontoauszüge nur beifügen, wenn die Behörde sie benötigt"),
            requiredDocumentsEn = listOf("Evidence for the request", "Add bank statements only if the authority needs them"),
            legalNoteDe = "Der Digitale Briefkasten Wiesbaden und andere amtliche Portale haben keine öffentliche Schnittstelle für automatische Uploads. Bitte die Dateien im offiziellen Kanal selbst hochladen und den Versand dokumentieren.",
            legalNoteEn = "The Wiesbaden digital mailbox and other official portals have no public interface for automatic uploads. Upload files in the official channel yourself and document the submission.",
        ),
    )

    fun authority(id: String): Authority = authorities.firstOrNull { it.id == id } ?: authorities.first { it.id == "custom" }
    fun template(id: String): ApplicationTemplate = templates.firstOrNull { it.id == id } ?: templates.last()

    fun renderTemplateText(
        text: String,
        profile: ApplicantProfile,
        authorityName: String,
        reference: String,
    ): String = text
        .replace("{{name}}", profile.fullName.ifBlank { "[Name]" })
        .replace("{{address}}", listOf(profile.street, profile.addressLine).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "[Anschrift]" })
        .replace("{{authority}}", authorityName.ifBlank { "[Behörde]" })
        .replace("{{reference}}", reference.ifBlank { "[Aktenzeichen]" })

    fun officialUrlFor(template: ApplicationTemplate, authority: Authority): String =
        template.officialUrl.ifBlank { authority.url }

    fun templatesFor(authorityId: String): List<ApplicationTemplate> = templates.filter { it.authorityId == authorityId }
}
