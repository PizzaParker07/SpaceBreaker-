package com.pizzaparker07.spacebreaker.content.research;

import com.pizzaparker07.spacebreaker.core.lang.Lang;

/** Every research string (items, lab GUI, research screen, messages, commands), English + Turkish. */
final class ResearchLang {
    static void add(Lang l) {
        l.add("itemGroup.spacebreaker.research", "Spacebreaker: Research", "Spacebreaker: Araştırma");
        // items
        l.add("item.spacebreaker.tech_disk", "Tech Disk", "Teknoloji Diski");
        l.add("item.spacebreaker.tech_disk.blank", "Blank Tech Disk", "Boş Teknoloji Diski");
        l.add("item.spacebreaker.tech_disk.named", "Tech Disk: %s", "Teknoloji Diski: %s");
        l.add("item.spacebreaker.field_sample", "Field Sample", "Saha Numunesi");
        l.add("item.spacebreaker.field_sample.named", "Field Sample (%s)", "Saha Numunesi (%s)");
        l.add("item.spacebreaker.experiment_data", "Experiment Record", "Deney Kaydı");
        l.add("item.spacebreaker.experiment_data.named", "Experiment Record (%s)", "Deney Kaydı (%s)");
        l.add("item.spacebreaker.sample_kit", "Sample Kit", "Numune Kiti");
        l.add("item.spacebreaker.guide_book", "Mission Tablet", "Görev Tableti");
        l.add("block.spacebreaker.research_lab", "Research Lab", "Araştırma Laboratuvarı");
        l.add("tooltip.spacebreaker.tech_disk.hint", "Analyse in a Research Lab to learn it", "Öğrenmek için Araştırma Laboratuvarı'nda incele");
        l.add("tooltip.spacebreaker.tech_disk.known", "Already known", "Zaten biliniyor");
        l.add("tooltip.spacebreaker.sample.hint", "Analyse in a Research Lab: may reveal a technology",
                "Araştırma Laboratuvarı'nda incele: bir teknolojiyi ortaya çıkarabilir");
        l.add("tooltip.spacebreaker.sample_kit", "Use on natural ground to take a field sample", "Saha numunesi almak için doğal zemine kullan");
        l.add("tooltip.spacebreaker.guide_book", "Field guide, research tree, next goals and the worlds", "Saha rehberi, araştırma ağacı, sıradaki hedefler ve dünyalar");
        l.add("tooltip.spacebreaker.research_lab", "Analyses tech disks and samples. Needs FE power.",
                "Teknoloji disklerini ve numuneleri inceler. FE enerjisi gerekir.");
        // sample kinds
        l.add("sample.spacebreaker.earth", "Earth", "Dünya");
        l.add("sample.spacebreaker.moon", "Moon", "Ay");
        l.add("sample.spacebreaker.mars", "Mars", "Mars");
        l.add("sample.spacebreaker.venus", "Venus", "Venüs");
        l.add("sample.spacebreaker.sun", "Sun", "Güneş");
        l.add("sample.spacebreaker.mercury", "Mercury", "Merkür");
        l.add("sample.spacebreaker.phobos", "Phobos", "Phobos");
        l.add("sample.spacebreaker.deimos", "Deimos", "Deimos");
        l.add("sample.spacebreaker.ceres", "Ceres", "Ceres");
        l.add("sample.spacebreaker.vesta", "Vesta", "Vesta");
        l.add("sample.spacebreaker.io", "Io", "Io");
        l.add("sample.spacebreaker.europa", "Europa", "Europa");
        l.add("sample.spacebreaker.ganymede", "Ganymede", "Ganymede");
        l.add("sample.spacebreaker.callisto", "Callisto", "Kallisto");
        l.add("sample.spacebreaker.titan", "Titan", "Titan");
        l.add("sample.spacebreaker.enceladus", "Enceladus", "Enceladus");
        l.add("sample.spacebreaker.miranda", "Miranda", "Miranda");
        l.add("sample.spacebreaker.ariel", "Ariel", "Ariel");
        l.add("sample.spacebreaker.titania", "Titania", "Titania");
        l.add("sample.spacebreaker.umbriel", "Umbriel", "Umbriel");
        l.add("sample.spacebreaker.oberon", "Oberon", "Oberon");
        l.add("sample.spacebreaker.nix", "Nix", "Nix");
        l.add("sample.spacebreaker.hydra", "Hydra", "Hydra");
        l.add("sample.spacebreaker.proteus", "Proteus", "Proteus");
        l.add("sample.spacebreaker.nereid", "Nereid", "Nereid");
        l.add("sample.spacebreaker.bennu", "Bennu", "Bennu");
        l.add("sample.spacebreaker.ryugu", "Ryugu", "Ryugu");
        l.add("sample.spacebreaker.eros", "Eros", "Eros");
        l.add("sample.spacebreaker.itokawa", "Itokawa", "Itokawa");
        l.add("sample.spacebreaker.churyumov_gerasimenko", "67P/Churyumov-Gerasimenko", "67P/Çuryumov-Gerasimenko");
        l.add("sample.spacebreaker.encke", "Encke", "Encke");
        l.add("sample.spacebreaker.halley", "Halley", "Halley");
        l.add("sample.spacebreaker.tempel_1", "Tempel 1", "Tempel 1");
        l.add("sample.spacebreaker.triton", "Triton", "Triton");
        l.add("sample.spacebreaker.pluto", "Pluto", "Plüton");
        l.add("sample.spacebreaker.charon", "Charon", "Charon");
        l.add("sample.spacebreaker.meteorite", "Meteorite", "Göktaşı");
        l.add("sample.spacebreaker.suborbital_flight", "Suborbital Flight", "Yörünge Altı Uçuş");
        l.add("sample.spacebreaker.orbital_survey", "Orbital Survey", "Yörünge Taraması");
        l.add("sample.spacebreaker.probe_landing", "Probe Landing", "Sonda İnişi");
        l.add("sample.spacebreaker.orbital_flight", "Orbital Flight", "Yörünge Uçuşu");
        // lab GUI
        l.add("container.spacebreaker.research_lab", "Research Lab", "Araştırma Laboratuvarı");
        l.add("gui.spacebreaker.lab.researcher", "Researcher: %s", "Araştırmacı: %s");
        l.add("gui.spacebreaker.lab.analysing", "Analysing: %s", "İnceleniyor: %s");
        l.add("gui.spacebreaker.lab.status.0", "Insert a tech disk or sample", "Bir teknoloji diski ya da numune koy");
        l.add("gui.spacebreaker.lab.status.1", "Analysing...", "İnceleniyor...");
        l.add("gui.spacebreaker.lab.status.2", "No power", "Enerji yok");
        l.add("gui.spacebreaker.lab.status.3", "Nothing new in this sample", "Bu numunede yeni bir şey yok");
        l.add("gui.spacebreaker.lab.status.4", "Take the result out first", "Önce sonucu dışarı al");
        l.add("gui.spacebreaker.lab.status.5", "Unreadable data", "Okunamayan veri");
        l.add("gui.spacebreaker.lab.status.6", "Researcher is offline", "Araştırmacı çevrimdışı");
        l.add("gui.spacebreaker.lab.status.7", "Learned: %s", "Öğrenildi: %s");
        l.add("gui.spacebreaker.lab.status.8", "Already known: %s", "Zaten biliniyor: %s");
        l.add("gui.spacebreaker.lab.status.9", "Missing prerequisites", "Ön koşul eksik");
        l.add("gui.spacebreaker.lab.energy", "%s / %s FE", "%s / %s FE");
        l.add("gui.spacebreaker.lab.draw", "Uses %s FE/t", "%s FE/t harcar");
        l.add("gui.spacebreaker.lab.time", "%s s left", "%s sn kaldı");
        l.add("gui.spacebreaker.lab.paused", "Paused: no power", "Durdu: enerji yok");
        l.add("gui.spacebreaker.lab.share.on", "Team sharing: on", "Takımla paylaşım: açık");
        l.add("gui.spacebreaker.lab.share.off", "Team sharing: off", "Takımla paylaşım: kapalı");
        l.add("gui.spacebreaker.lab.share.tip", "When on, everyone in your scoreboard team learns what this lab finds.",
                "Açıkken, skor tablosu takımındaki herkes bu laboratuvarın bulduklarını öğrenir.");
        l.add("gui.spacebreaker.lab.tree", "Research tree", "Araştırma ağacı");
        // research screen
        l.add("gui.spacebreaker.research.title", "Research", "Araştırma");
        l.add("gui.spacebreaker.research.progress", "%s of %s technologies", "%s / %s teknoloji");
        l.add("gui.spacebreaker.research.known", "Known", "Biliniyor");
        l.add("gui.spacebreaker.research.available", "Ready to research", "Araştırmaya hazır");
        l.add("gui.spacebreaker.research.locked", "Locked", "Kilitli");
        l.add("gui.spacebreaker.research.tier", "Phase %s", "Faz %s");
        l.add("gui.spacebreaker.research.requires", "Requires:", "Gerekenler:");
        l.add("gui.spacebreaker.research.sources", "Learn from: tech disk", "Öğrenme yolu: teknoloji diski");
        l.add("gui.spacebreaker.research.sources_samples", "Learn from: tech disk, or analysing %s",
                "Öğrenme yolu: teknoloji diski ya da %s incelemesi");
        l.add("gui.spacebreaker.research.cost", "%s s, %s FE/t in a lab", "Laboratuvarda %s sn, %s FE/t");
        l.add("gui.spacebreaker.research.hint", "Drag to move · scroll to zoom", "Taşımak için sürükle · yakınlaştırmak için kaydır");
        l.add("key.spacebreaker.research", "Mission tablet: research tree", "Görev tableti: araştırma ağacı");
        l.add("key.spacebreaker.guide", "Mission tablet: field guide", "Görev tableti: saha rehberi");
        // mission tablet
        l.add("gui.spacebreaker.tablet.tab.guide", "Field guide", "Saha rehberi");
        l.add("gui.spacebreaker.tablet.tab.tech", "Technology", "Teknoloji");
        l.add("gui.spacebreaker.tablet.tab.missions", "Missions", "Görevler");
        l.add("gui.spacebreaker.tablet.tab.planets", "Worlds", "Dünyalar");
        l.add("gui.spacebreaker.tablet.tab_tip", "%s  [%s]", "%s  [%s]");
        l.add("gui.spacebreaker.tablet.header", "SPACEBREAKER · MISSION CONTROL", "SPACEBREAKER · GÖREV KONTROL");
        l.add("gui.spacebreaker.tablet.clock", "%s · %s", "%s · %s");
        l.add("gui.spacebreaker.tablet.day", "DAY", "GÜN");
        l.add("gui.spacebreaker.tablet.footer", "1-5: apps · Esc: close", "1-5: uygulamalar · Esc: kapat");
        l.add("gui.spacebreaker.tablet.footer.app", "0: home · 1-5: apps · Esc: back", "0: ana ekran · 1-5: uygulamalar · Esc: geri");
        l.add("gui.spacebreaker.tablet.tab.map", "Map", "Harita");
        // cockpit displays (labels fitted by client/ui/TextFit; see CockpitLayout)
        l.add("cockpit.spacebreaker.lamp.low_fuel", "LOW FUEL", "DÜŞÜK YAKIT");
        l.add("cockpit.spacebreaker.lamp.gear", "LANDING GEAR", "İNİŞ TAKIMI");
        l.add("cockpit.spacebreaker.lamp.assist", "LANDING ASSIST", "DESTEK");
        l.add("cockpit.spacebreaker.lamp.emergency", "EMERGENCY RETURN", "ACİL DÖNÜŞ");
        l.add("cockpit.spacebreaker.page.thrust", "THRUST / FUEL", "İTKİ / YAKIT");
        l.add("cockpit.spacebreaker.page.flight", "FLIGHT", "UÇUŞ");
        l.add("cockpit.spacebreaker.page.nav", "NAV", "NAV");
        l.add("cockpit.spacebreaker.hud.free_look", "FREE LOOK", "SERBEST BAKIŞ");
        l.add("gui.spacebreaker.tablet.planets.orbit", "%s AU from the Sun · day %s · year %s", "Güneş'e %s AB · gün %s · yıl %s");
        l.add("gui.spacebreaker.tablet.planets.days", "days", "gün");
        l.add("gui.spacebreaker.tablet.planets.years", "years", "yıl");
        l.add("gui.spacebreaker.tablet.missions.step", "Step %s of %s", "Adım %s / %s");
        l.add("gui.spacebreaker.tablet.home", "Home", "Ana ekran");
        l.add("gui.spacebreaker.tablet.home_tip", "Home  [0]", "Ana ekran  [0]");
        l.add("gui.spacebreaker.tablet.os", "SPACEBREAKER  MISSION OS", "SPACEBREAKER  GÖREV OS");
        l.add("gui.spacebreaker.tablet.home.hello", "Welcome back, %s.", "Tekrar hoş geldin, %s.");
        l.add("gui.spacebreaker.tablet.home.tech", "TECHNOLOGIES", "TEKNOLOJİLER");
        l.add("gui.spacebreaker.tablet.home.here", "YOU ARE HERE", "BURADASIN");
        l.add("gui.spacebreaker.tablet.map.title", "SOLAR SYSTEM", "GÜNEŞ SİSTEMİ");
        l.add("gui.spacebreaker.tablet.map.you", "Your world", "Bulunduğun dünya");
        l.add("gui.spacebreaker.tablet.map.world", "A world to visit", "Gidilecek bir dünya");
        l.add("gui.spacebreaker.tablet.map.scale", "Distances squeezed", "Uzaklıklar sıkıştırıldı");
        l.add("gui.spacebreaker.tablet.map.hint", "Click a world to open it · wheel: zoom", "Açmak için bir dünyaya tıkla · tekerlek: yakınlaştır");
        l.add("gui.spacebreaker.tablet.map.au", "%s AU from the sun", "Güneşe %s AB");
        l.add("gui.spacebreaker.tablet.boot.0", "MISSION TABLET", "GÖREV TABLETİ");
        l.add("gui.spacebreaker.tablet.boot.1", "Link to mission control ... OK", "Görev kontrol bağlantısı ... TAMAM");
        l.add("gui.spacebreaker.tablet.boot.2", "Star catalogue ... loaded", "Yıldız kataloğu ... yüklendi");
        l.add("gui.spacebreaker.tablet.boot.3", "Suit telemetry ... OK", "Giysi telemetrisi ... TAMAM");
        l.add("gui.spacebreaker.tablet.missions.road", "THE ROAD", "YOL HARİTASI");
        l.add("gui.spacebreaker.tablet.missions.count", "%s / %s done", "%s / %s tamam");
        l.add("gui.spacebreaker.tablet.missions.next", "NEXT GOAL", "SIRADAKİ HEDEF");
        l.add("gui.spacebreaker.tablet.missions.all_done", "Every goal done. The Solar System is yours.", "Bütün hedefler tamam. Güneş Sistemi senin.");
        l.add("gui.spacebreaker.tablet.missions.unknown", "Not in reach yet", "Henüz ulaşılmadı");
        l.add("gui.spacebreaker.tablet.missions.read", "Read in the guide ▶", "Rehberde oku ▶");
        l.add("gui.spacebreaker.tablet.missions.steps", "STEPS", "ADIMLAR");
        l.add("gui.spacebreaker.tablet.missions.after", "After that: %s", "Ardından: %s");
        l.add("gui.spacebreaker.tablet.missions.log", "MISSION LOG", "GÖREV GÜNLÜĞÜ");
        l.add("gui.spacebreaker.tablet.missions.log_empty", "Nothing done yet. Open the field guide to start.", "Henüz bir şey tamamlanmadı. Başlamak için saha rehberini aç.");
        l.add("gui.spacebreaker.tablet.planets.gravity", "Gravity", "Yerçekimi");
        l.add("gui.spacebreaker.tablet.planets.temperature", "Day / night", "Gündüz / gece");
        l.add("gui.spacebreaker.tablet.planets.air", "Air", "Hava");
        l.add("key.categories.spacebreaker", "Spacebreaker", "Spacebreaker");
        l.add("toast.spacebreaker.tech_learned", "Technology learned!", "Teknoloji öğrenildi!");
        l.add("toast.spacebreaker.tech_learned_many", "%s technologies learned!", "%s teknoloji öğrenildi!");
        // guide
        l.add("gui.spacebreaker.guide.title", "Field Guide", "Saha Rehberi");
        l.add("gui.spacebreaker.guide.search", "Search...", "Ara...");
        l.add("gui.spacebreaker.guide.results", "Search results", "Arama sonuçları");
        l.add("gui.spacebreaker.guide.none", "Nothing found", "Hiçbir şey bulunamadı");
        l.add("gui.spacebreaker.guide.back", "Back", "Geri");
        l.add("gui.spacebreaker.guide.forward", "Forward", "İleri");
        l.add("gui.spacebreaker.guide.contents", "Contents", "İçindekiler");
        l.add("gui.spacebreaker.guide.start_here", "Where to start", "Nereden başlamalı");
        l.add("gui.spacebreaker.guide.pick_topic", "Pick a topic on the left to see its chapters here.", "Bölümlerini burada görmek için soldan bir konu seç.");
        l.add("gui.spacebreaker.guide.intro", "Click a chapter to open it. Arrows or the mouse wheel turn pages; the ribbons on the right jump between topics.",
                "Açmak için bir bölüme tıkla. Sayfaları oklarla ya da fare tekerleğiyle çevir; sağdaki şeritler konular arasında atlar.");
        l.add("gui.spacebreaker.guide.research_needed", "Related research: %s", "İlgili araştırma: %s");
        l.add("gui.spacebreaker.guide.recipe_info", "%s FE/t · %s s", "%s FE/t · %s sn");
        l.add("gui.spacebreaker.guide.recipe_time", "%s s", "%s sn");
        l.add("gui.spacebreaker.guide.show_hologram", "Show hologram", "Hologramı göster");
        l.add("gui.spacebreaker.guide.show_hologram.hint", "Loads this structure into the Hologram Projector in your hand",
                "Bu yapıyı elindeki Hologram Projektörüne yükler");
        l.add("gui.spacebreaker.guide.hologram_selected", "Projector ready: %s. Use it on a block to place the hologram.",
                "Projektör hazır: %s. Hologramı yerleştirmek için bir bloğa kullan.");
        l.add("gui.spacebreaker.guide.no_recipe", "Recipe %s not found", "%s tarifi bulunamadı");
        // messages
        l.add("message.spacebreaker.tech_learned", "You learned a new technology: %s", "Yeni bir teknoloji öğrendin: %s");
        l.add("message.spacebreaker.requires_tech", "Requires technology: %s", "Gereken teknoloji: %s");
        l.add("message.spacebreaker.orbit_data", "You reached orbit! Your flight records became Orbital Flight data: analyse them in a Research Lab.",
                "Yörüngeye ulaştın! Uçuş kayıtların Yörünge Uçuşu verisine dönüştü: onları bir Araştırma Laboratuvarında incele.");
        l.add("message.spacebreaker.sample_taken", "Took a field sample (%s)", "Saha numunesi alındı (%s)");
        // commands
        l.add("commands.spacebreaker.research.unknown", "Unknown technology %s", "Bilinmeyen teknoloji %s");
        l.add("commands.spacebreaker.research.learned", "Taught %s to %s player(s)", "%s, %s oyuncuya öğretildi");
        l.add("commands.spacebreaker.research.forgot", "Removed %s from %s player(s)", "%s, %s oyuncudan kaldırıldı");
        l.add("commands.spacebreaker.research.learned_all", "Taught %s technologies", "%s teknoloji öğretildi");
        l.add("commands.spacebreaker.research.forgot_all", "Removed %s technologies", "%s teknoloji kaldırıldı");
        l.add("commands.spacebreaker.research.list", "%s knows %s of %s technologies:", "%s, %s / %s teknolojiyi biliyor:");
    }

    private ResearchLang() {
    }
}
