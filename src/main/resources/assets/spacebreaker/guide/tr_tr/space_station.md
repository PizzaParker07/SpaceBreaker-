---
title: Uzay İstasyonu
icon: spacebreaker:docking_port
items: [spacebreaker:station_kit, spacebreaker:habitat_kit, spacebreaker:station_hull, spacebreaker:station_window, spacebreaker:docking_port, spacebreaker:station_bunk, spacebreaker:fuel_depot, spacebreaker:solar_array, spacebreaker:crew_capsule_large, spacebreaker:cargo_module, spacebreaker:station_core_module, spacebreaker:docking_module, spacebreaker:habitation_module, spacebreaker:airlock_module, spacebreaker:solar_wings, spacebreaker:shipyard_module, spacebreaker:shipyard_console, spacebreaker:station_hatch]
research: spacebreaker:space_stations
---
Yörüngede bir ev, atölye ve yakıt deposu. Roketini her seferinde yerden doldurmak zorunda kalmazsın.

{items spacebreaker:station_kit spacebreaker:station_hull spacebreaker:station_window spacebreaker:docking_port}

## Kurulum
1. Yörüngeye bir {item spacebreaker:station_kit} götür ve boşlukta kullan: **5×5** bir gövde zemini açılır.
2. {item spacebreaker:station_hull} ve {item spacebreaker:station_window} ile duvarları ve tavanı ör.
3. İçine bir {item spacebreaker:oxygen_distributor} koy: kapalı oda basınçlanır, kask çıkarabilirsin. → [Üssün Havası](base_air)
4. Dışarıya bir {item spacebreaker:docking_port} tak.

## İstasyon modülleri {#modules}
{items spacebreaker:station_core_module spacebreaker:docking_module}
Hazır modüller standart **ağızlardan** birleşir: yürüme yüksekliğinde 3 × 3'lük bir açıklık; bir şey bağlı değilken dokuz {item spacebreaker:station_hatch} ile kapalıdır (ortadaki işaretlidir).
- **{item spacebreaker:station_core_module}** (7 × 7 × 7): istasyonun kalbi; {item spacebreaker:station_core}, oksijen dağıtıcı, tavan ışıkları, çatıda bir yanaşma portu ve üstünde birer pencere olan dört yan ağız.
- **{item spacebreaker:docking_module}** (5 × 5 × 7): ucunda yanaşma portu olan kısa bir tünel.

**Elle:** modülü bir ağzın kapağına kullan. Duvara dayanarak kurulur ve iki duvar kısa bir geçide açılır; iki modül tek bir hava odası olur. Yörüngede boşlukta kullanılan bir çekirdek yeni bir istasyon kurar (başka yerde "İstasyon çekirdeği yalnızca yörüngede açılabilir" der). Elinde modül varken bir ağza bakarsan nereye geleceğinin taslağı görünür: yer varsa yeşil, yolda bir şey varsa kırmızı.

**Roketle:** modüller kapsül yuvasına takılır. Modül taşıyan roket yörüngesindeki istasyona yanaşır ve modülü çekirdek konsolunda bekletir; almak için konsolu aç. 512 blok içinde istasyon yoksa çekirdek modülü roketin önünde yeni bir istasyon açar, roket de onun çatısına kenetlenir.
{recipe spacebreaker:rocketry/station_core_module}
{recipe spacebreaker:rocketry/docking_module}

### Yaşam, hava kilidi ve enerji {#stage2}
{items spacebreaker:habitation_module spacebreaker:airlock_module spacebreaker:solar_wings}
- **{item spacebreaker:habitation_module}** (7 × 5 × 9): uyku bölmelerinde üç ranza, iki fıçı dolap, iki pencere bandı, tavan ışıkları ve istasyonu büyütmek için uçta kapalı bir ağız.
- **{item spacebreaker:airlock_module}** (5 × 5 × 5): istasyona açılan bir kayar kapı, uzaya açılan bir kayar kapı ve aralarında tehlike şeritleriyle çevrili küçük bir oda. İki kapı birbirine kilitlidir: biri açıkken ötekini istersen, önce açık olan kapanır ve döngüyü tamamlar. İkisi hiçbir zaman aynı anda açık olmaz; sen dışarı çıkarken istasyon havasını korur.
- **{item spacebreaker:solar_wings}**: gövdenin dışına kurulur, ağız kapalı kalır; ortadaki kapak istasyonu besleyen bir batarya bankasına dönüşür. Döner bir eklemden ızgara ve bakır kablodan bir kol uzanır; üstünde her yanda ikişer olmak üzere **dört güneş paneli dizisi** ve ucunda bir anten vardır.

Bunlar da çekirdek ve kenetlenme modülü gibi bağlanır ve teslim edilir.
{recipe spacebreaker:rocketry/habitation_module}
{recipe spacebreaker:rocketry/airlock_module}
{recipe spacebreaker:rocketry/solar_wings}

## Tersane {#shipyard}
{items spacebreaker:shipyard_module spacebreaker:shipyard_console}
Kendi uzay aracını burada tasarlar, inşa eder ve uçurursun.

**Kurulum:** {item spacebreaker:shipyard_module}'ü çekirdeğin bir ağzına kullan. Gövdenin dışında açık bir **15 × 15 × 31** çerçeve kurulur: içinde bir araçlık yuva (en fazla **13 × 13 × 29**), ağızda bir yanaşma portu, bir yakıt deposu, projektörler ve ağzın yanında {item spacebreaker:shipyard_console}.

**Garaj:** konsola {key key.use} ile bak. Araç ortada döner; sürükleyerek çevir, tekerlekle yakınlaş.
{image spacebreaker:textures/gui/guide/garage.png 144 81}
- **Askeri** ve **Sivil/Bilim** sekmeleri iki hattın modüllerini listeler: köşeli zırhlı gövdeler ya da yuvarlak kapsül ve tanklar. İki hat karışabilir; aralarına kendiliğinden bir bağlantı bileziği girer.
- Yuvalar: **burun**, üç taneye kadar **gövde**, **motor**, sonra **kanatlar**, **RCS**, **sensör**, **iniş takımı** ve **bağlantı noktaları**. Bir yuvaya tıkla, modül seç.
- Bir modülün üstüne gelmek onu hemen araçta gösterir. Sağdaki çubuklar ne değişeceğini söyler: **yeşil** daha iyi, **kırmızı** daha kötü. En üstte dolu tankla **Δv** yazar; sayıların kendisi çubuğun ipucundadır.
- Gerekenler: bir **burun** (kokpit ve yanaşma portu onda), bir **motor**, yakıtlı bir **gövde**, **RCS** ve en fazla **29 blok** uzunluk. Eksik olan kırmızıyla yazar; hepsi tamamsa **İnşaya hazır ✔** der.

**Boya:** **Boya** sekmesinde ana, ikincil ve şerit rengini 16 renklik paletten seç; sonra **desen** (düz, koyu karın, yarış şeritleri, ok, orta bant, kamuflaj), **amblem** ve **yıpranma**. Boyaya dokunmadıkça araç hattının fabrika boyasını taşır (askeri: koyu gri ve turuncu şerit; sivil: beyaz ve mavi şerit), burun değişirse o da değişir. Seçtiğin boya hiç değişmez.

**Klavye:** Tab sekme değiştirir, ↑↓ seçer, Enter ya da → uygular, ← geri gider; boya sekmesinde ←→ değeri değiştirir. A/D ve W/S aracı çevirir, +/- yakınlaştırır. **Ctrl+S** kaydeder, **Ctrl+Enter** inşa eder.

**İnşa:** **İnşa et**'e bas. Malzemeler envanterinden alınır; listesi alttaki **Maliyet** satırının ipucundadır. Yaratıcı modda bedavadır. Kaydedilen tasarım yuvada soluk bir **hologram** olarak durur; inşa edilince parçalar kuyruktan buruna birer birer yerine oturur ve araç burnundan porta kenetlenir.
{image spacebreaker:textures/gui/guide/berth_hologram.png 144 81}

**Uçmak:** araca {key key.use} ile bin. Bakış yönü aracı çevirir; {key key.forward}/{key key.back} bakış yönünde, {key key.left}/{key key.right} yana, {key key.jump} yukarı iter. Yuvadayken itici ateşlemek kenetleri bırakır. {key key.spacebreaker.ship_assist} uçuş desteğini açar ve kapatır; açıkken yere yaklaşınca iniş yavaş tutulur. Uzayda {key key.spacebreaker.ship_warp_up}/{key key.spacebreaker.ship_warp_down} zamanı hızlandırır ve yavaşlatır; istasyon kuşağındaysan {key key.spacebreaker.ship_pocket} istasyon yörüngesine girer. İnmek için {key key.sneak}.

**Yakıt ikmali:** araç yuvaya kenetliyken tersanenin {item spacebreaker:fuel_depot}'sundan yakıt alır: metan ve sıvı oksijen, nükleer motorda sıvı hidrojen. Depoyu boru ya da kovayla doldur, ona enerji ver. Depo boşsa ya da enerjisi yoksa pilot uyarılır; garajda yuvadaki aracın yakıt çubuğu görünür. Yaratıcı modda kenetli araç anında ve bedava dolar.

**Acil dönüş:** yakıtın biter de inemezsen, yolculuk sahnesindeyken {key key.sneak}'i **3 saniye** basılı tut; ekranın ortasında geri sayım çıkar, bırakırsan iptal olur. Süre dolunca araç ve mürettebat merkez gezegenin istasyon cebine taşınır; tanklar olduğu gibi kalır ve sohbete kalan Δv yazılır: orada yakıt ikmali yap. Cep yoksa sen yeniden doğma noktana dönersin, araç da spawn'ın yanında yüzeye park edilir. İstasyon cebinde ve yüzeyde {key key.sneak} her zamanki gibi araçtan indirir.
{recipe spacebreaker:rocketry/shipyard_module}

## Yaşam modülü kiti
{items spacebreaker:habitat_kit}
Elle duvar örmekle uğraşmak istemiyorsan yörüngede bir {item spacebreaker:habitat_kit} kullan. Önünde **7×5×7** sızdırmaz bir oda açılır:
- pencere şeridi olan gövde duvarları ve sana bakan bir hava kilidi kapısı,
- karşı duvarda bir {item spacebreaker:docking_port},
- ortada bir {item spacebreaker:oxygen_distributor} ve bir köşede bir {item spacebreaker:station_bunk},
- çatıda bir güneş paneli dizisi, altında tavana gömülü bir {item spacebreaker:battery_bank} ve tavandan odaya sarkan bir kablo ucu: odadaki makineleri buraya bağla.

> Dağıtıcıya bir oksijen tüpü tak ya da oksijen borula: oda havayla dolar. Önündeki alan boş değilse kit açılmaz.

{page}
## Ranza
{items spacebreaker:station_bunk}
Dünya dışında yatak çalışmaz. {item spacebreaker:station_bunk} kullanınca **yeniden doğma noktan** ranzanın üstü olur; istasyonda, Ay'da ya da herhangi bir dünyada.

## Yakıt deposu
{items spacebreaker:fuel_depot}
{item spacebreaker:fuel_depot} yakıtı ve sıvı oksijeni saklar ve **8 blok** içindeki yanaşma portlarına bağlı roketlere pompalar. Pompa çalışırken **40 FE/t** harcar; güneş panellerinden kabloyla besle.

> Yakıtı istasyona tankla taşı: tanklar kırılınca içeriğini korur. → [Kriyojenik](cryogenics)

## Güneş paneli dizisi
{items spacebreaker:solar_array}
{item spacebreaker:solar_array} tek blokluk tabanda üç panel taşır ve en fazla **60 FE/t** üretir. Yörüngede de gece olur: her tur yaklaşık **12000 tick** sürer ve bunun üçte birine yakını gezegenin gölgesinde geçer. Gölgede paneller ve dizi **hiç üretmez**: gece için bir {item spacebreaker:battery_bank} kur. → [Gece ve enerji](power#night)

## Yanaşma
- İstasyonu olan bir yörüngeye varan mürettebatlı roket en yakın yanaşma portunun **36 blok** uzağında belirir. Hızla yaklaşır, son metreleri manevra iticileriyle ağır ağır alır ve bir tık sesiyle kilitlenir: **"Yanaşıldı"**. Yaklaşma sırasında kimse inemez.
- Portun **12 blok** yakınındaki yörüngedeki bir roketten mürettebat istasyona iner ve geri biner.
- Porta borulanan yakıt ve sıvı oksijen yanaşan rokete akar: istasyon bir **yakıt deposu** olur.

## Kargo roketi
{items spacebreaker:cargo_module}
Malzemeyi kendin taşımak zorunda değilsin. Montaj tezgâhında kapsül yerine bir {item spacebreaker:cargo_module} tak: **27 yuvalı** bir ambar olur ve roket insansız uçar.
- **Yörünge hedefi:** istasyona yanaşır. **Yüzey hedefi:** en yakın {item spacebreaker:landing_beacon}'ne iner.
- Varınca ambarı portun ya da işaretin **4 blok** yakınındaki **sandıklara ve shulker kutularına** boşaltır, en yakından başlayarak. Makinelere hiçbir şey koymaz.
- **Variller giden kutusudur:** oraya koyduğun eşyalar bir sonraki seferde yüklenir.
{recipe spacebreaker:rocketry/cargo_module}

### Otomatik sefer
Dünya yüzeyi dışındaki bir hedefe fırlatılan kargo roketi, kalktığı yerle hedef arasında kendi kendine gidip gelir (örneğin Ay üssü ↔ Ay yörüngesindeki istasyon). Her uçta: sandıklara boşaltır → varillerden yükler → **200 tick** bekler (yakıt deposu onu doldurur) → öbür uca uçar. Ambar boşsa ya da yakıt yetmezse bekler ve sana bir kez haber verir.

> Fırlatma konsolunun son satırı seferin durumunu gösterir: sonraki durak, ambarın doluluğu ve roketin yüklediğini, yük ya da yakıt beklediğini veya yolda olduğunu.

> Seferi açıp kapatmak için rokete {key key.sneak} basılıyken boş elle {key key.use} yap.

> Sığmayan eşyalar ambarda kalır; sohbete kaç eşyanın beklediği yazılır. Portun ya da işaretin yanına yeterince sandık koy.

## Büyük kapsül
{items spacebreaker:crew_capsule_large}
{item spacebreaker:crew_capsule_large} **üç kişi** taşır; {tech spacebreaker:heavy_launch} ile açılır.
