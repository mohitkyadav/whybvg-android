package com.mohitkyadav.whyberlin.core

// Full translation table (mirrors L10n.swift §13) with {placeholder} interpolation.
// Service-warning text is upstream German and never routed through here.

object L {
    enum class Key {
        SETTINGS, STOPS, OFFLINE, FILTER_ALL,
        MODE_SUBURBAN, MODE_SUBWAY, MODE_TRAM, MODE_BUS, MODE_REGIONAL, MODE_EXPRESS, MODE_FERRY,
        NEARBY, LOCATION_PROMPT, USE_MY_LOCATION, LOCATING, NO_NEARBY_STOPS,
        LOCATION_DENIED, LOCATION_INSECURE, LOCATION_UNAVAILABLE,
        DONE, THEME, THEME_SYSTEM, THEME_LIGHT, THEME_DARK, LANGUAGE,
        REFRESH_INTERVAL, MAX_DEPARTURES, ADD_STOP, SEARCH_PLACEHOLDER, SEARCHING,
        SEARCH_FAILED, NO_STOPS_FOUND, YOUR_STOPS, RESET, NO_FAVOURITES, REMOVE, REMOVE_ARIA,
        NO_STOPS_SELECTED, NOW, MIN, CANCELLED, NO_DEPARTURES, LOAD_ERROR, RETRY,
        UPDATED_AGO, SERVICE_INFO, NEXT, PLATFORM, DATA_VIA, ABOUT, DISCLAIMER
    }

    private data class Tr(val en: String, val de: String, val pt: String) {
        fun value(lang: AppLanguage): String = when (lang) {
            AppLanguage.EN -> en
            AppLanguage.DE -> de
            AppLanguage.PT -> pt
        }
    }

    fun t(key: Key, args: Map<String, String> = emptyMap(), language: AppLanguage): String {
        var s = (table[key] ?: Tr(key.name, key.name, key.name)).value(language)
        for ((name, value) in args) s = s.replace("{$name}", value)
        return s
    }

    private val table: Map<Key, Tr> = mapOf(
        Key.SETTINGS to Tr("Settings", "Einstellungen", "Configurações"),
        Key.STOPS to Tr("Stops", "Haltestellen", "Paradas"),
        Key.OFFLINE to Tr("Offline", "Offline", "Sem conexão"),
        Key.FILTER_ALL to Tr("All", "Alle", "Todos"),
        Key.MODE_SUBURBAN to Tr("S-Bahn", "S-Bahn", "S-Bahn"),
        Key.MODE_SUBWAY to Tr("U-Bahn", "U-Bahn", "U-Bahn"),
        Key.MODE_TRAM to Tr("Tram", "Tram", "Bonde"),
        Key.MODE_BUS to Tr("Bus", "Bus", "Ônibus"),
        Key.MODE_REGIONAL to Tr("Regional", "Regional", "Regional"),
        Key.MODE_EXPRESS to Tr("Express", "Express", "Expresso"),
        Key.MODE_FERRY to Tr("Ferry", "Fähre", "Balsa"),
        Key.NEARBY to Tr("Nearby", "In der Nähe", "Por perto"),
        Key.LOCATION_PROMPT to Tr(
            "See departures from the stops closest to you.",
            "Zeige Abfahrten von den Haltestellen in deiner Nähe.",
            "Veja partidas das paradas mais próximas de você."),
        Key.USE_MY_LOCATION to Tr("Use my location", "Meinen Standort verwenden", "Usar minha localização"),
        Key.LOCATING to Tr("Finding nearby stops…", "Suche Haltestellen in der Nähe…", "Procurando paradas próximas…"),
        Key.NO_NEARBY_STOPS to Tr("No stops found near you.", "Keine Haltestellen in der Nähe gefunden.", "Nenhuma parada encontrada por perto."),
        Key.LOCATION_DENIED to Tr(
            "Location access denied. Allow it in Settings, then try again.",
            "Standortzugriff verweigert. Erlaube ihn in den Einstellungen und versuche es erneut.",
            "Acesso à localização negado. Permita nas Configurações e tente novamente."),
        Key.LOCATION_INSECURE to Tr(
            "Location needs a secure (HTTPS) connection.",
            "Standort erfordert eine sichere (HTTPS-)Verbindung.",
            "A localização requer uma conexão segura (HTTPS)."),
        Key.LOCATION_UNAVAILABLE to Tr("Could not determine your location.", "Standort konnte nicht ermittelt werden.", "Não foi possível determinar sua localização."),
        Key.DONE to Tr("Done", "Fertig", "Concluído"),
        Key.THEME to Tr("Theme", "Design", "Tema"),
        Key.THEME_SYSTEM to Tr("System", "System", "Sistema"),
        Key.THEME_LIGHT to Tr("Light", "Hell", "Claro"),
        Key.THEME_DARK to Tr("Dark", "Dunkel", "Escuro"),
        Key.LANGUAGE to Tr("Language", "Sprache", "Idioma"),
        Key.REFRESH_INTERVAL to Tr("Refresh interval", "Aktualisierungsintervall", "Intervalo de atualização"),
        Key.MAX_DEPARTURES to Tr("Departures shown", "Angezeigte Abfahrten", "Partidas exibidas"),
        Key.ADD_STOP to Tr("Add stop", "Haltestelle hinzufügen", "Adicionar parada"),
        Key.SEARCH_PLACEHOLDER to Tr("Type a name, e.g. Alexanderplatz", "Name eingeben, z. B. Alexanderplatz", "Digite um nome, ex. Alexanderplatz"),
        Key.SEARCHING to Tr("Searching…", "Suche…", "Buscando…"),
        Key.SEARCH_FAILED to Tr("Search failed. Try again.", "Suche fehlgeschlagen. Erneut versuchen.", "Falha na busca. Tente novamente."),
        Key.NO_STOPS_FOUND to Tr("No stops found.", "Keine Haltestellen gefunden.", "Nenhuma parada encontrada."),
        Key.YOUR_STOPS to Tr("Your stops", "Deine Haltestellen", "Suas paradas"),
        Key.RESET to Tr("Reset", "Zurücksetzen", "Redefinir"),
        Key.NO_FAVOURITES to Tr("No stops yet. Search above to add some.", "Noch keine Haltestellen. Suche oben, um welche hinzuzufügen.", "Nenhuma parada ainda. Busque acima para adicionar."),
        Key.REMOVE to Tr("Remove", "Entfernen", "Remover"),
        Key.REMOVE_ARIA to Tr("Remove {name}", "{name} entfernen", "Remover {name}"),
        Key.NO_STOPS_SELECTED to Tr("No stops selected.", "Keine Haltestellen ausgewählt.", "Nenhuma parada selecionada."),
        Key.NOW to Tr("now", "jetzt", "agora"),
        Key.MIN to Tr("min", "Min", "min"),
        Key.CANCELLED to Tr("cancelled", "fällt aus", "cancelado"),
        Key.NO_DEPARTURES to Tr("No departures in the next {min} minutes.", "Keine Abfahrten in den nächsten {min} Minuten.", "Sem partidas nos próximos {min} minutos."),
        Key.LOAD_ERROR to Tr("Could not load data.", "Daten konnten nicht geladen werden.", "Não foi possível carregar os dados."),
        Key.RETRY to Tr("Retry", "Erneut", "Tentar de novo"),
        Key.UPDATED_AGO to Tr("{s}s ago", "vor {s}s", "há {s}s"),
        Key.SERVICE_INFO to Tr("Service info ({n})", "Hinweise ({n})", "Avisos ({n})"),
        Key.NEXT to Tr("next", "nächste", "próxima"),
        Key.PLATFORM to Tr("Pl. {p}", "Gl. {p}", "Plat. {p}"),
        Key.DATA_VIA to Tr("Data: VBB via", "Daten: VBB via", "Dados: VBB via"),
        Key.ABOUT to Tr("About & disclaimer", "Über & Haftungsausschluss", "Sobre & aviso legal"),
        Key.DISCLAIMER to Tr(
            "whyberlin is an independent hobby project — not affiliated with or endorsed by VBB, BVG, or Deutsche Bahn. Live data comes from the unofficial transport.rest API. Transit product logos are © VBB.",
            "whyberlin ist ein unabhängiges Hobbyprojekt – nicht mit VBB, BVG oder der Deutschen Bahn verbunden oder von ihnen unterstützt. Echtzeitdaten stammen von der inoffiziellen transport.rest-API. Produktsignets © VBB.",
            "whyberlin é um projeto independente — sem afiliação ou endosso da VBB, BVG ou Deutsche Bahn. Os dados em tempo real vêm da API não oficial transport.rest. Logos dos meios de transporte © VBB."),
    )
}
