# Shake Client

**Polski** | [English](README.en.md)

(id moda i plik configu dalej `pvptricks`, więc ustawienia i bindy zostają.)

Mod kliencki pod Fabric 26.3 (wymaga Fabric API i Javy 25). Wersja na 1.21.11 leży w `legacy/mc1.21.11`. Ustawienia: `config/pvptricks.json` albo GUI w grze.

## Zrzuty ekranu

![GUI](docs/gui.png)

![Menu](docs/menu.png)

## Klawisze

Do zmiany w Opcje → Sterowanie → kategoria „PvP Tricks”.

| Klawisz | Funkcja |
| --- | --- |
| Prawy Shift | GUI z ustawieniami |
| Mysz 5 (boczny przód) | Knockback displacement |
| V | Attribute swap |
| R | Lunge swap |
| J | Hit w ticku ognia/trucizny (wł./wył.) |
| ' | Timing pod tarczę (wł./wył.) |
| [ | Wagonik TNT pod strzałę (wł./wył.) |
| Z | Lunge displacement |
| H | Timing krytyków (wł./wył.) |
| U | Topór na tarczę (wł./wył.) |
| ] | Stun slam (wł./wył.) |
| . | Easy 360 (skok wokół ściany 1-3 bloki) |
| Mysz 4 (boczny tył) | Wind charge pod nogi |
| O | Perła w wind charge |
| , | Elytra swap |
| `\` | MLG wiadrem (wł./wył.) |
| Lewy Alt | Ucieczka na elytrze |
| ` (pod Esc) | Spear macing |
| Prawy Alt | Back stab na elytrze (uzbrój) |
| = | Double tap (wł./wył.) |
| Prawy Ctrl | Wsparcie celowania (wł./wył.) |
| 0 | Auto mace (wł./wył.) |
| F7 | Skok z krawędzi w ostatnim ticku (wł./wył.) |
| F8 | Czy doskoczę (wł./wył.) |
| Home | Perła na łóżko (bedwars) |
| Num 5 | Przyjaciel: dodaj/usuń gracza, na którego patrzysz |
| C | Zoom (przytrzymanie albo przełącznik) |
| K | Perła w gracza |

Domyślne klawisze są dobrane tak, żeby nie kolidowały z vanillą (także z kombinacjami F3) ani z modami z paczki Fabulously Optimized + femboy, wWaypoints, autosneak, freecam, zoomify.

Knockback displacement, attribute swap, lunge swap i lunge displacement mają dwa tryby:

- **samo wciśnięcie** uzbraja technikę na jedno następne uderzenie (ponowne wciśnięcie rozbraja),
- **Shift + klawisz** włącza ją na stałe; kolejne wciśnięcie klawisza ją wyłącza.

Aktywne funkcje widać w prawym dolnym rogu ekranu (panel można przesunąć, patrz HUD).

Prawy Shift otwiera ClickGUI: panel na kategorię („Na klik”, „Automaty”, „Ruch”, „Parkour”, „Mace”, „Celowanie”, „Gracze”, „Klient”), w każdym moduły. LPM na module włącza/wyłącza go (włączony ma podświetlenie w kolorze akcentu), PPM rozwija jego ustawienia (przełączniki, wybory, suwaki, „Pokaż u mnie” i bind), ŚPM ustawia bind od razu. Moduły działające tylko pod klawiszem (wind charge, perła, elytra, Easy 360, perła na łóżko...) nie mają podświetlenia, LPM też je rozwija. Panel przesuwa się za nagłówek, PPM na nagłówku go zwija, kółko przewija wszystkie panele, a pisanie z klawiatury filtruje moduły (pole na dole). Opis najechanego elementu jest na dole ekranu. W „Klient” > ClickGUI: kolor akcentu (też tęcza), kosmiczne tło za panelami (zamiast rozmycia), rozmycie tła, kosmiczne menu główne (niebo z planetą, zorzą i górami zamiast panoramy, logo Shake zamiast napisu Minecraft), wielkość menu, ułożenie paneli od nowa i „Klasyczne menu” (stare GUI z zakładkami, te same ustawienia). Miejsca paneli zapisują się w configu. W lewym dolnym rogu menu jest logo (drgające „S”) z wersją.

Watermark w lewym górnym rogu ekranu: logo, „Shake Client” w kolorze akcentu i do wyboru wersja, FPS, ping i adres serwera („Klient” > Watermark). Chowa się przy F3. Przesuwa się go i zmienia wielkość (kółko) na ekranie „Przesuń HUD...”, tak jak panele HUD.

**Nowe moduły (1.15.0), bez domyślnego klawisza** (bind: ŚPM na module w ClickGUI):
- **Auto sprint** („Ruch”): sprint jak trzymany Ctrl, gdy idziesz do przodu i gra na to pozwala.
- **Scaffold** („Ruch”): tryb *Legit* nic nie stawia, tylko na krawędzi bloku wciska na kilka ticków Shift, żebyś nie spadł (opcje: tylko z blokiem w ręce, tylko idąc tyłem, długość Shifta). Tryb *Stawianie* sam kładzie bloki z hotbara pod nogami, opcjonalnie wysyłając serwerowi spojrzenie na blok.
- **Storage ESP** („Render”): skrzynie, ender chesty, shulkery, beczki (i opcjonalnie lejki/piece) przez ściany, z wypełnieniem i liniami.
- **Item ESP** („Render”): leżące przedmioty w kolorze rzadkości, z nazwą i ilością.
- **Freecam** („Render”): kamera lata swobodnie (WASD, spacja/Shift, Ctrl szybciej), gracz stoi i nic nie robi.

**1.16.0:**
- **Anti-miss** („Automaty”): klik ataku w powietrze nie idzie do gry, więc pudło nie resetuje naładowania ciosu (opcja: tylko z bronią).
- **Fullbright** („Render”): pełna jasność, z suwakiem siły.
- **Block ESP** („Render”): łóżka, spawnery, ancient debris, diamenty, szmaragdy przez ściany; chunki skanowane po kilka na tick.
- **Hit color** („Render”): uderzony cel błyska obrysem w kolorze akcentu, nad nim unosi się liczba zabranego zdrowia.
- **Celownik** („Render”): własny celownik w kolorze akcentu (długość, przerwa, grubość, kropka, obrys, pasek naładowania ciosu).

## Funkcje

### Knockback displacement
Tuż przed pakietem ataku mod wysyła serwerowi obrót o inny yaw, a zaraz po nim przywraca prawdziwy. Przeciwnik leci w lewo, w prawo, do ciebie, pod własnym kątem albo w stronę wybraną automatycznie.

**Auto (w przepaść)**: przy każdym hicie mod liczy, gdzie poleci cel, dla czterech kierunków (przód, lewo, prawo, do ciebie). Odrzut liczy tak jak serwer (bazowe 0,4 od ciebie, potem sterowany odrzut ze sprintu i Knockback, z odpornością celu), a lot symuluje tick po ticku z kolizjami z blokami wokół (`KbAuto`). Wygrywa kierunek, który wrzuca cel w lawę albo w pustkę, potem ten, po którym spada ponad 6 kratek w dół za krawędź. Gdy żaden tego nie robi, mod wybiera ten, po którym cel ląduje najbliżej krawędzi, a gdy i tego nie ma, zostaje zwykły hit w przód. Ruch samego celu (jego klawiszy) mod nie zna, więc gracz, który akurat ucieka w bok, może polecieć inaczej.

Sterować da się tylko dodatkowym odrzutem (sprint, enchant Knockback). Bazowe 0.4 od samego obrażenia serwer liczy z pozycji i zawsze pcha od ciebie. Dlatego domyślnie włączona jest opcja **Wymuś odrzut ze sprintu**: mod wysyła start sprintu przed każdym takim hitem, bo serwer kasuje sprint po pierwszym uderzeniu i kolejne hity w combo nie mają już dodatkowego odrzutu.

### Attribute swap
W jednym ticku: zmiana slotu na broń 2, atak, powrót na broń 1. Obrażenia i szybkość ataku liczą się z broni 1, enchanty z broni 2. Musisz trzymać broń 1 w chwili uderzenia.

### Lunge swap
Lewy przycisk z dowolnym przedmiotem w ręce robi pchnięcie włócznią z hotbara (mod sam ją znajduje, preferuje tę z Lunge). Minimalne naładowanie pchnięcia serwer liczy z szybkości ataku przedmiotu, który trzymasz, a nie włóczni.

### Lunge displacement
Serwer liczy kierunek Lunge z obrotu gracza, który ma u siebie. Tuż przed pakietem pchnięcia mod wysyła mu inny yaw, a zaraz po nim prawdziwy, więc Lunge rzuca cię w lewo, w prawo, do tyłu albo pod własnym kątem, a kamera stoi w miejscu. Bez włóczni w ręce mod sięga po nią z hotbara tak jak przy lunge swap.

Samo pchnięcie też idzie w ustawioną stronę, więc nie trafia tego, na co patrzysz. To technika do ruchu, nie do zadawania obrażeń.

### Hit w ticku ognia/trucizny
Gdy cel się pali albo ma truciznę lub withera, trzymanie przycisku ataku bije zgrane z tickami tych obrażeń:

- **W ticku** - hit tuż po ticku obrażeń. Cel ma wtedy nietykalność, więc hit wchodzi bez bazowego odrzutu i zostaje tylko ten sterowany przez knockback displacement.
- **Między tickami** - hit po wygaśnięciu nietykalności, z pełnym odrzutem.

Tarczy to nie omija: zablokowany hit jest zablokowany.

### Timing pod tarczę
Gdy cel ma tarczę, trzymanie przycisku ataku bije tylko wtedy, gdy tarcza nie zablokuje hitu: jest opuszczona, dopiero podnoszona (pierwsze ticki, zależnie od pingu) albo stoisz za plecami. Z toporem w ręce albo z włączonym toporem na tarczę bije od razu, żeby wyłączyć tarczę.

### Topór na tarczę
Gdy uderzasz w podniesioną tarczę, ten jeden hit idzie toporem z hotbara: zmiana slotu, atak i powrót na twoją broń w jednym ticku. Hit jest zablokowany, ale wyłącza tarczę na 5 sekund. Pozostałe techniki uzbrojone na jeden hit nie zużywają się na tym uderzeniu.

Gra wyłącza tarczę toporem tylko graczom. Mob z tarczą dalej ją trzyma.

### Stun slam
Gdy spadasz z mace na gracza, który trzyma tarczę, mod wysyła w jednym ticku dwa hity: toporem z hotbara (wyłącza tarczę) i od razu mace. Zablokowany hit toporem nie zużywa upadku, więc mace wchodzi z pełnym bonusem za wysokość. Bazowe obrażenia mace są wtedy małe (atak nie jest naładowany), ale bonus za upadek serwer dolicza w całości. Działa, gdy upadek ma ponad 1,5 kratki.

### Timing krytyków
W skoku trzymanie przycisku ataku albo kliknięcie w trakcie wznoszenia bije dopiero wtedy, gdy zaczynasz spadać, czyli gdy hit wejdzie jako krytyk. Na ziemi klikasz normalnie.

Opcja **Zdejmij sprint na hit** (domyślnie włączona): serwer nie daje krytyka w sprincie, więc mod wyłącza sprint tuż przed hitem i włącza go zaraz po nim. Z wymuszonym sprintem z knockback displacement to się wyklucza: taki hit jest sprintowy, nie krytyczny.

### Wagonik TNT pod strzałę
Po strzale z łuku z Flame mod liczy, gdzie spadnie strzała, i stawia tam tor oraz wagonik z TNT. Płonąca strzała detonuje wagonik. Tory i wagonik muszą być na hotbarze, a miejsce w zasięgu ręki (ok. 4,5 kratki), czyli strzelasz w ziemię blisko siebie.

### Easy 360
Parkourowy skok wokół ściany z krótkiego rozbiegu (np. 2 kratki rozbiegu, ściana na drodze, lądowanie za nią). Stajesz na rozbiegu przodem do ściany i wciskasz `.`. Mod znajduje ścianę przed tobą (w odległości 1-3 kratek, na wysokości nóg albo głowy) i mierzy jej długość: 1, 2 albo 3 bloki. Lądowanie to blok tuż za ścianą, na tej samej wysokości albo do 2 kratek niżej. Tor liczy w tle z miejsca, w którym stoisz (symulacja ruchu gracza tick po ticku, `JumpSim` + `NeoPlanner`), więc gra się nie zacina; przy dłuższej ścianie liczenie trwa do 1,5 s i trzeba wtedy stać w miejscu. Potem mod sam obraca kamerę i trzyma W, sprint, strafe i skok. Po lądowaniu puszcza klawisze. Stronę okrążania ustawiasz w GUI (auto, lewa, prawa).

Planer losuje tory i poprawia te, które prawie się udały. W testach offline (rozbieg 1-3 kratek) neo wokół 1 i 2 bloków wychodziło za każdym razem. Wokół 3 bloków na płasko nie znalazł toru w żadnej z milionów prób: fizyka gry na to nie pozwala. Z lądowaniem 2 kratki niżej wychodzi zawsze, a 1 kratkę niżej tylko czasem.

Gdy mod nie znajdzie toru albo ruch w grze rozjedzie się z wyliczonym o ponad 0,1 kratki (lód, slime, efekty, lag), skok jest przerywany z komunikatem. Ponowne wciśnięcie też przerywa (także w trakcie liczenia).

### Skok z krawędzi w ostatnim ticku
Klawisz F7 albo GUI („Parkour”). Gdy zbiegasz z krawędzi bloku, mod wciska skok dokładnie w ostatnim ticku, w którym gra jeszcze liczy cię jako stojącego. Gra sprawdza ziemię przed ruchem w poziomie, więc pierwszy tick ze stopami za krawędzią to ostatnia chwila na skok. To najdłuższy skok z danego rozbiegu, bez zgadywania momentu. Domyślnie działa tylko w sprincie, żeby zwykłe zejście z bloku chodem dalej spadało. Nie skacze przy schodzeniu po schodach i płytach (spadek poniżej 0,6 kratki), w wodzie, na drabinie, w kucaniu ani gdy sam trzymasz spację.

### Czy doskoczę
Klawisz F8 albo GUI („Parkour”). Blok, na który patrzysz (do 12 kratek), dostaje kolorową ramkę na wierzchu (widoczną przez bloki), w świecie widać tor stóp, a pod celownikiem krótki napis. Mod symuluje trzy sposoby:

- **zielony** - doskoczysz, skacząc od razu,
- **żółty** - doskoczysz po rozbiegu z miejsca, w którym stoisz: biegnij prosto na blok i skacz w ostatnim ticku przed krawędzią (ze skokiem z krawędzi mod zrobi to sam),
- **pomarańczowy** - tylko z pełnym rozpędem sprintu, czyli cofnij się po dłuższy rozbieg,
- **czerwony** - zwykłym skokiem się nie da; napis pokazuje, ile kratek brakuje.

Symulacja traktuje każdy blok z kolizją jak pełny sześcian i nie zna lodu, slime'a ani efektów. Zakłada bieg prosto na środek bloku, bez 45 strafe.

### Perła na łóżko (bedwars)
Klawisz Home. Spójrz mniej więcej w stronę łóżka (do 30° od celownika, do 90 kratek) i wciśnij: mod rzuca perłę z hotbara w jednym ticku. Przytrzymanie klawisza pokazuje najpierw podgląd (tor, ramkę celu, kwadrat w miejscu, w którym staniesz, i szansę pod celownikiem), a rzut idzie po puszczeniu. Z opcją „Pokaż” kamera przelatuje na kąt rzutu i wraca, a ręka i hotbar pokazują perłę.

**Dokąd naprawdę przenosi perła.** Gra nie teleportuje cię w miejsce uderzenia perły, tylko tam, gdzie perła była na początku ticka, w którym uderzyła. Przy płaskim rzucie to nawet ponad kratkę przed miejscem uderzenia i do pół kratki nad nim. Mod celuje tym punktem: dla każdego kąta liczy lot tick po ticku tak jak serwer, bierze punkt teleportu i sprawdza, na czym staniesz, gdy z niego spadniesz (hitbox 0,6 × 0,6). Zostają kąty, przy których stajesz na celu.

**Rozrzut.** Serwer dodaje do każdego rzutu małe losowe odchylenie, którego nie da się wyłączyć. Dlatego mod sprawdza kandydatów rzutami z takim odchyleniem (najlepszych po 256) i bierze kąt, po którym najczęściej stajesz na celu; tę szansę widać w podglądzie i po rzucie. Płaski tor leci krótko i rozrzut ledwo go rusza, ale opada prawie poziomo, więc łatwo przelatuje nad łóżkiem albo spada tuż przed nim. Wysoki łuk leci kilka sekund, ale spada stromo. Tor w GUI: auto (większa szansa, przy równej szybszy), płaski albo wysoki.

Gdy perła już leci, mod zna jej prawdziwą prędkość (z rozrzutem) i od razu pisze nad hotbarem, czy staniesz na celu, czy rozrzut zniósł ją obok.

Cel (GUI):

- **na łóżko**: dokładnie na łóżku, a gdy jest obudowane, na wierzchu osłony nad nim,
- **blok przed łóżkiem**: blok obok łóżka od twojej strony,
- **łóżko albo blok przed nim**: którekolwiek z nich; mod rzuca płasko tak, żeby bok łóżka (albo osłony) zatrzymał perłę, gdy poleci za daleko. To najpewniejszy tryb.

Szanse z symulacji (fizyka 1.21.2+, płaski teren, ty i łóżko na tej samej wysokości; 10 000 losowych rzutów na każdy układ):

| Odległość | Na łóżko | Łóżko albo blok przed nim |
|---|---|---|
| 4 kratki | 100% | 100% |
| 12 kratek | 96% | 100% |
| 18 kratek | 63-69% | 99-100% |
| 30 kratek | 66-78% | 98-100% |
| 45 kratek | 69% | 92% |

Na samo łóżko z daleka nie da się więcej: płaski tor ma w ostatnim ticku okno ok. 0,3 kratki w pionie, a wysoki łuk leci ponad 4 s i rozrzut znosi go średnio o 0,6 kratki. Pomaga podejście bliżej albo rzut z góry (z 8 kratek wyżej, 18 kratek od łóżka: 98%).

Tuż przed rzutem mod wysyła serwerowi sam obrót. Serwer 1.8 bierze z niego kierunek rzutu, a nowy po takim pakiecie nie dolicza perle twojego ruchu, więc rzut w biegu leci tak samo jak z miejsca.

**Fizyka serwera** (GUI): serwery liczą lot perły na trzy sposoby: od 1.21.2 najpierw opadanie, potem ruch; 1.9-1.21.1 najpierw ruch; 1.8 (przez ViaVersion) jak 1.9, ale perła startuje 0,16 kratki w prawo, w kucaniu z wyższych oczu, i zatrzymuje się też na trawie czy pochodniach. Na dalekich rzutach różnica to 1-2 kratki. W trybie auto mod rozpoznaje fizykę z każdej twojej perły, także rzuconej ręcznie: porównuje miejsce, w które cię przeniosła, z lotem policzonym na oba sposoby i pamięta wynik dla serwera. Przed pierwszą perłą na nowym serwerze liczy jak 1.21.2+ (albo jak 1.8, gdy świat ma starą wysokość 0-255). Na serwerach 1.9-1.20 perła rzucona w skoku dostaje jeszcze prędkość, którą serwer sam ci policzył, więc tam najlepiej rzucać, stojąc na ziemi.

### Wind charge pod nogi
Mysz 4 rzuca wind charge z hotbara prosto w dół i, gdy stoisz na ziemi, od razu skacze. Wszystko w jednym ticku, wracasz na swój slot.

### Perła w wind charge
Klawisz O rzuca perłę, a po ustawionej liczbie ticków wind charge w tę samą stronę: prosto w górę albo tam, gdzie patrzysz. Wind charge leci stałą prędkością, perła zwalnia. Gdy wind charge ją wyprzedzi, perła w niego trafia i teleportuje cię w to miejsce w powietrzu, bez czekania, aż spadnie. Większy odstęp to dalsze miejsce spotkania.

### Elytra swap
Klawisz `,` zamienia elytrę z napierśnikiem albo odwrotnie. Przedmiot z hotbara zakłada prawym przyciskiem (jak ręcznie), a z reszty ekwipunku kliknięciami w slot.

### MLG wiadrem
Włączane klawiszem `\` albo w GUI („Automaty”). Gdy spadasz z wysokości, z której upadek by bolał (po hicie mace, z elytry, z klifu), mod tuż przed ziemią (1-2 ticki przed lądowaniem) wylewa wodę z wiadra z hotbara pod nogi, celując w górę bloku, na który spadniesz. Woda kasuje obrażenia od upadku. 2 ticki po lądowaniu mod nabiera ją z powrotem pustym wiadrem. Z podglądem kamera patrzy w dół jak przy ręcznym MLG.

Nie działa w Netherze (woda paruje), gdy już jesteś w wodzie, przy lądowaniu na slime, sianie albo sypkim śniegu i ze slow falling. Przy bardzo szybkim spadku (dziesiątki kratek) w ostatnim ticku ziemia bywa jeszcze poza zasięgiem ręki (4,5 kratki od oczu) i woda nie zdąży; to samo ograniczenie ma ręczny MLG.

### Ucieczka na elytrze
Lewy Alt: jedna sekwencja rozłożona na kolejne ticki. Wind charge pod nogi ze skokiem, w następnym ticku zamiana napierśnika na elytrę (jak klawisz M, z hotbara albo z ekwipunku), po ustawionej liczbie ticków (GUI, domyślnie 5) otwarcie elytry i fajerwerk z hotbara w kierunku, w który patrzysz. Po wylądowaniu (na ziemi albo w wodzie) napierśnik wraca na miejsce.

Wciśnięte w powietrzu pomija wind charge: od razu elytra, otwarcie i fajerwerk; w trakcie lotu daje kolejny fajerwerk. Ponowne wciśnięcie przed otwarciem przerywa (napierśnik i tak wróci po lądowaniu). Potrzebne: fajerwerk na hotbarze, elytra w ekwipunku, a z ziemi także wind charge.

### Double tap (dwa totemy)
Klawisz `=` albo GUI („Automaty”). Gdy spadasz z mace na cel, mod w jednym ticku uderza najpierw mieczem z hotbara (bez miecza toporem), a zaraz potem slamem mace. Jeśli miecz zabija, cel zużywa totem. Drugi hit w czasie nietykalności zadaje nadwyżkę ponad pierwszy, a bonus mace za upadek serwer dolicza w całości. Dlatego mace przebija absorpcję z totemu i zbija drugi totem albo zabija, zanim cel zdąży założyć nowy. Gdy cel ma podniesioną tarczę, pierwszeństwo ma stun slam.

Koszt: bazowe obrażenia mace są wtedy małe (atak nie jest naładowany), liczy się bonus za wysokość. W teście upadek z 8 kratek na gracza z totemami w obu rękach zbił oba totemy, a bez double tapa tylko jeden.

### Auto mace
Strona „Mace”, przełącznik pod klawiszem 0. Gdy spadasz z wysokości, przy której mace dostaje bonus (ponad 1,5 kratki upadku), mod sam uderza mace z hotbara w najbliższy cel w zasięgu ręki (gracze mają pierwszeństwo, gracze w kreatywnym i drużyna są pomijani). Hit idzie w ostatnim ticku, w którym cel jest jeszcze w zasięgu, czyli z najdłuższym upadkiem. Raz na jeden spadek. Po hicie w ręce wraca to, co trzymałeś.

- **Potem wind charge** (domyślnie wł.) - tick po hicie wind charge z hotbara pod nogi, żeby wybić się w górę na kolejny slam.
- **Tylko gracze** - nie bije mobów.

W locie na elytrze auto mace nie działa (serwer w locie obcina upadek, bonusu i tak by nie było). Do ataku z lotu jest back stab.

### Napierśnik przy hicie mace
Strona „Mace”, domyślnie wł. Gdy uderzasz mace (sam, przez auto mace, double tap albo spear macing) i masz na sobie elytrę, mod tuż przed hitem zakłada napierśnik z ekwipunku (z hotbara albo z reszty ekwipunku). Pakiety zmiany idą przed pakietem ataku, więc serwer przy hicie widzi już napierśnik. W back stabie z włączonym ponownym otwarciem elytry elytra zostaje.

### Spear macing
Klawisz `` ` ``. Z ziemi: wind charge pod nogi ze skokiem. W powietrzu: pchnięcie włócznią z Lunge w stronę celu, a potem w spadku slam mace z hotbara w ostatnim ticku, w którym cel jest w zasięgu (im później, tym większy bonus). Mod liczy, ile przeleci doskok w czasie, który został do spadnięcia na wysokość celu, i pcha dopiero wtedy, gdy wylądujesz nad celem, a nie za nim (Lunge III z samego szczytu przerzuciłby o kilkanaście kratek). Cel to ten pod celownikiem albo najbliższy przed tobą; gracze mają pierwszeństwo. Potrzebne: włócznia i mace na hotbarze, z ziemi także wind charge.

### Back stab na elytrze
Prawy Alt uzbraja technikę. Lecisz na elytrze na cel, a mod w odpowiedniej chwili zamyka elytrę, odwraca cię do celu i uderza mace. Serwer przy szybowaniu co tick obcina upadek do 1 kratki, więc samo nurkowanie nie daje bonusu mace. Liczy się tylko swobodny spadek po zamknięciu elytry. Dlatego mod co tick symuluje tor spadku „gdybym teraz zamknął” i zamyka elytrę najwcześniej, jak się da, tak żeby ten tor dalej przechodził w zasięgu celu. Hit pada w ostatnim ticku w zasięgu. Gdy spadek nigdy by nie doniósł, mod i tak uderza w ostatniej chwili przelotu, ale z małym bonusem. Opcja **Wznów lot**: po hicie elytra otwiera się z powrotem.

### Wsparcie celowania
Strona „Cel / HUD” w GUI, przełącznik pod prawym Ctrl. Kamera obraca się co klatkę tą samą drogą co ruch myszy, więc wygląda to jak ręczne celowanie.

- **Pomoc** - gdy celownik zjedzie z hitboxu przeciwnika, jest do niego przyciągany. Na hitboxie nic się nie dzieje i celujesz sam. Domyślnie tylko przy trzymanym (albo przed chwilą klikniętym) ataku.
- **Celuje za mnie** - celownik sam trzyma się klatki piersiowej celu.
- **Siła** (1-100%): w pomocy, jak mocno przyciąga; w trybie „celuje za mnie”, jak płynnie dochodzi do celu (100 = natychmiast).
- **Zasięg**, **pole widzenia**, **tylko gracze**. Mod nie celuje przez ściany, w graczy w trybie kreatywnym ani w drużynę.

Na serwerach z anticheatem płynny tryb pomocy z małą siłą jest najmniej widoczny. „Celuje za mnie” na 100% obraca kamerę skokowo i łatwo go wykryć.

### HUD: lista włączonych i panel bindów
Na stronie „Cel / HUD” są dwa panele:

- **Lista włączonych** (domyślnie włączona, prawy dolny róg) - co jest teraz włączone albo uzbrojone.
- **Panel bindów** (domyślnie wyłączony, lewa strona) - `[klawisz] funkcja` dla każdego bindu PvP Tricks. Funkcja włączona albo w trakcie działania świeci na zielono. Funkcje bez przypisanego klawisza są pomijane, a zmiana bindu w Opcjach od razu pokazuje się w panelu.

Przycisk **Przesuń HUD...** otwiera ekran edycji paneli:

- **lewy przycisk** - przeciągasz panel,
- **kółko myszy** nad panelem - większy/mniejszy (50-200%),
- **prawy przycisk** na bindzie - chowasz go z panelu (na ekranie edycji zostaje przekreślony, ponowne kliknięcie go przywraca); „Pokaż schowane bindy” przywraca wszystkie,
- przyciski włączają i wyłączają panele, a „Domyślne miejsca i wielkość” przywraca ustawienie startowe.

 Panel trzyma się najbliższej krawędzi: przy prawej krawędzi tekst jest wyrównany do prawej, przy dolnej panel rośnie w górę. Dzięki temu zostaje na miejscu po zmianie rozmiaru okna. Pozycje zapisują się w configu.

### Miejsce upadku perły
Włączane w GUI na stronie „Ruch i widok”. Rysowane co klatkę liniami w świecie.

- **Przed rzutem** (perła w ręce): turkusowa linia toru dla aktualnego celowania (z twoim ruchem) i okrąg w miejscu upadku, a pod celownikiem odległość. Serwer losuje rozrzut każdego rzutu (do 0,017 na każdej osi kierunku), więc dokładnego punktu przed rzutem nie ma: typowo perła spada ok. 0,5 kratki od środka, na dalekim rzucie do 2 kratek. Okrąg ma promień policzony z tego rozrzutu dla danego rzutu i mieści ok. 9 rzutów na 10.
- **Po rzucie**: twoja perła dostaje pomarańczowy tor i okrąg, liczone raz z pozycji i prędkości, z którymi się pojawiła (już z wylosowanym rozrzutem). To jest dokładne miejsce upadku.

Znacznik widać także przez bloki; na ścianie zamiast okręgu jest kwadrat. Trafienia w gracza lub moba po drodze i bloków postawionych w trakcie lotu mod nie przewiduje.

### HP nad graczami
Do nazwy nad głową innych graczy mod dopisuje ich HP (20 = pełne życie), a absorpcję na złoto. Kolor zmienia się z zielonego przez żółty na czerwony. Niektóre serwery wysyłają fałszywe HP innych graczy i wtedy liczba jest nieprawdziwa.

### ESP graczy
Strona „Gracze”. Innych graczy widać przez ściany; każdy element ma własny przełącznik:

- **Ramka hitboxu** - prostopadłościan wokół gracza.
- **Obrys sylwetki** - ten sam efekt, którym gra rysuje świecenie; widać kształt modelu, nie tylko pudełko. Mod liczy listę świecących raz na tick, bo obrys sprawdza też mod EntityCulling z innego wątku, a przy okazji nie chowa graczy za ścianą.
- **Linia od celownika** - od twoich oczu do środka gracza.
- **Podpis** - nick, HP i odległość pod nogami; dalej niż 12 kratek rośnie z odległością, żeby dało się go przeczytać.

Wszystko rysowane ponad światem, więc widać przez bloki. **Zasięg** 8-256 kratek. Kolor: „Drużyna” bierze kolor scoreboardu (bez drużyny czerwony), „Zdrowie” idzie z zielonego przez żółty na czerwony. Przyjaciele są zawsze błękitni, niezależnie od trybu. Gracze w trybie kreatywnym i widzowie nie są pokazywani.

### Przyjaciele
Lista osób, których mod nie atakuje. Strona „Gracze” → **Lista przyjaciół (N)...**: dodawanie po nicku w polu na górze albo kliknięciem gracza z listy serwera. W grze szybciej: **Num 5**, patrząc na gracza (ponowne wciśnięcie usuwa). Dodani zostają w configu, także gdy ich nie ma na serwerze.

- Przyjaciel ma **błękitną gwiazdkę** przed nickiem nad głową.
- **Hity nie wychodzą** - ręka macha, ale serwer nie dostaje pakietu ataku. Pchnięcie włócznią nie wychodzi, gdy przyjaciel stoi na jego linii.
- **Wsparcie celowania**, **auto mace** i hity z powietrza pomijają przyjaciół.
- W **ESP** są błękitni.

Nie chroni przed obrażeniami obszarowymi (zamach mieczem, wybuchy) ani przed strzałami. Główny przełącznik „Włączone” wyłącza ochronę na jedną rundę, ale lista zostaje - przydatne, gdy gracie przeciwko sobie.

### Podgląd
Techniki dzieją się w jednym ticku, więc normalnie nic z nich nie widać. Podgląd sprawia, że u ciebie wygląda to tak, jakbyś robił je sam. Na stronie „Podgląd” każdy tryb ma własny przełącznik:

- **Knockback displacement, lunge displacement** - kamera przelatuje na kąt, który dostał serwer, i wraca jak po flicku. To tylko obraz: celownik i kierunek ruchu zostają tam, gdzie były.
- **Double tap, spear macing, back stab** - ręka i hotbar pokazują miecz, włócznię albo mace, a kamera obraca się w stronę pchnięcia i celu.
- **MLG, ucieczka na elytrze** - kamera przelatuje w dół (na wodę / przy wind chargu), a ręka i hotbar pokazują wiadro, wind charge, elytrę i fajerwerk.
- **Attribute swap, lunge swap, topór na tarczę, stun slam, wagonik TNT, wind charge, perła, elytra** - przez 6 ticków ręka i ramka na hotbarze pokazują przedmiot, na który mod przeskoczył, z normalną animacją zmiany przedmiotu.
- **Hit w ticku, timing pod tarczę, timing krytyków** - pod celownikiem napis, na co mod czeka.

### Shake Client 1.17.0: nowe moduły
- **Auto totem** (Auto): gdy w drugiej ręce nie ma totemu, przekłada go z ekwipunku (opcjonalnie dopiero przy niskim HP).
- **Auto perła** (Ruch): na klawisz albo samo przy niskim HP rzuca perłę w bezpieczne miejsce z dala od przeciwnika.
- **Bridge assist** (Ruch): przy cofaniu z blokiem w ręce i patrzeniu w dół płynnie ustawia kamerę na ścianę bloku do mostkowania.
- **No render** (Render): bez ognia na ekranie, nakładki wody, dyni, przechylenia przy obrażeniach, opcjonalnie eksplozji i animacji totemu.
- **Kosmiczne niebo** (Render): nocą w Overworldzie niebo rysowane własnym shaderem (jak w shaderpackach): migoczące gwiazdy wychodzące po kolei o zmierzchu, Droga Mleczna z pasmami pyłu, mgławice w kolorach akcentu, planeta z pierścieniami, księżyc z kraterami i fazami z gry, zorza polarna wysoko nad terenem, rzadkie meteory i roje oraz granatowe niebo. W Endzie zamiast nieba gry czarna dziura z obracającym się dyskiem akrecyjnym i ugięciem światła gwiazd (nad wyspą główną, patrząc ze spawnu), widoczna także w trakcie walki ze smokiem, kiedy gra normalnie chowa niebo we mgle. Drogę Mleczną liczy raz wątek w tle.
- **Panel HUD**: keystrokes z CPS, efekty mikstur, ekwipunek, koordynaty (z przeliczeniem na Nether) i licznik combo. Każdy panel przesuwa się w "Przesuń HUD" (scroll zmienia rozmiar, prawy klik włącza/wyłącza).

### Shake Client 1.20.0: zoom, triggerbot, perły na gracza
- **Zoom** („Render”, klawisz C): przybliża widok o ustawioną krotność (2-30×). Tryb klawisza: przytrzymanie albo przełącznik. Animacja przybliżania (do wyłączenia, czas 0-1000 ms). Kółko myszy w trakcie zooma przybliża i oddala (od 1×, bez górnego limitu) zamiast zmieniać slot, a pod celownikiem widać na chwilę aktualne przybliżenie; opcjonalnie zostaje ono na następny zoom. Czułość myszy maleje razem z przybliżeniem. Przy trzymanym F3 zoom nie reaguje (F3+C to kombinacja gry).
- **Triggerbot** („Celowanie”, bez domyślnego klawisza): gdy celownik jest na przeciwniku, a cios jest naładowany (próg 50-100%), mod sam klika atak, opcjonalnie z losowym opóźnieniem 0-6 ticków. Klik idzie tą samą drogą co kliknięcie myszą, więc działają na nim knockback displacement, swapy, timing krytyków i tarczy oraz ochrona przyjaciół. Pomija drużynę, graczy w kreatywnym i stojaki na zbroję; opcje „Tylko gracze” i „Tylko z bronią”.
- **Perła w gracza** („Ruch”, klawisz K): wyjmuje perłę z hotbara i rzuca ją tak, żebyś wylądował przy graczu pod celownikiem (albo najbliższym celownikowi, do 25° i 80 kratek). Tryb *wyprzedź* liczy, gdzie gracz będzie, kiedy perła spadnie (jego prędkość z ostatnich ticków razy czas lotu, kilka przybliżeń) i dokłada ustawione wyprzedzenie (0-6 kratek); *auto* wyprzedza tylko, gdy gracz się od ciebie oddala. Mod porównuje punkt teleportu (pozycja perły na początku ticka uderzenia), a przed rzutem wysyła sam obrót jak perła na łóżko, więc rzut w biegu leci jak z miejsca.
- **Pościg perłą** („Ruch”, bez domyślnego klawisza): gdy przeciwnik rzuci perłę, mod z pakietu jej pojawienia się zna jej start i prędkość (z rozrzutem), liczy, dokąd go przeniesie, i od razu rzuca twoją perłę jak najbliżej tego miejsca. Ustawienia: zasięg, dokładność (rzuca tylko, gdy wylądujesz najwyżej tyle kratek od niego) i opóźnienie. Przyjaciół i drużynę pomija. Serwery 1.8 nie podają właściciela perły, więc tam nie działa.

Lot perły w obu modułach liczony jest fizyką 1.21.2+ (najpierw opadanie, potem ruch), bez rozrzutu serwera; na serwerach 1.8-1.21.1 daleki rzut może trafić 1-2 kratki obok.

### Shake Client 1.21.0: crystal, anchor, pajęczyny, obrona i komendy
Wszystkie nowe moduły startują wyłączone i bez klawisza.

- **Auto crystal** („Automaty”): trzy osobne przełączniki. *Detonuj kryształy* (domyślnie jedyny włączony) uderza kryształ zaraz po tym, jak go postawisz. *Stawiaj kryształy* sam kładzie je na obsydianie lub bedrocku tam, gdzie najmocniej zranią najbliższego przeciwnika. *Stawiaj obsydian* dokłada obsydian, gdy przy celu nie ma dobrego. „Tylko moje kryształy” pomija cudze. Mod liczy obrażenia tak jak serwer (zasłonięcie, poziom trudności, pancerz, ochrona) i nie detonuje, gdy wybuch by cię zabił. Totem się nie liczy.
- **Anchor na klik** („Na klik”): jeden klawisz stawia anchor, ładuje go glowstone i detonuje. Ta sama ochrona przed samobójstwem. W wymiarze, w którym anchor nie wybucha (Nether), nic nie robi.
- **Pajęczyna pod nogi** („Na klik”): klawisz stawia pajęczynę tam, gdzie cel zaraz będzie (jego ruch + ping). Osobny przełącznik „Sama po hicie”.
- **Anti-web** („Automaty”): w pajęczynie wylewa wodę z wiadra, a potem ją zabiera. W Netherze nie działa.
- **Auto tarcza** („Automaty”): podnosi tarczę na mace z góry i na strzały. Bierze ją z lewej ręki, a gdy jest tam totem, z hotbara. Tarcza kryje tylko przód, więc bez opcji „Obróć kamerę do zagrożenia” idzie w górę tylko, gdy stoisz przodem.
- **Auto refill** („Automaty”): dokłada na hotbar perły, wind charge i złote jabłka z plecaka, bez otwierania ekwipunku.
- **Auto gapple** („Automaty”): poniżej progu HP je zwykłe jabłko, przy bardzo niskim enchantowane. Czeka najwyżej pół sekundy na twój naładowany hit.
- **Mace alarm** („Mace”): strzałka, dźwięk, czas do uderzenia i szacowane obrażenia, gdy ktoś z mace jest nad tobą.
- **Kill effect** („Render”): efekt i napis (np. „Nick ✿ x3”) po zabiciu gracza. Style: kwiat wiśni, czarna dziura, piorun, lód, supernowa albo losowy. Od 1.26.0 poznaje zabójstwa także po wiadomościach serwera.
- **Auto armor**: zakłada najlepszą zbroję z ekwipunku i wymienia prawie zepsute części.
- **Clutch blokami**: łapie cię blokiem, gdy spadasz z mostu albo w pustkę, i kładzie coś miękkiego przed lądowaniem.
- **Celownik łuku**: kropka w miejscu, w które trzeba wycelować, żeby trafić biegnącego gracza.
- **Wytrzymałość zbroi**, **Panel przeciwnika**, **Cooldowny** („HUD”): trzy panele do PvP.

**Komendy na czacie** (prefiks `;`):

| Komenda | Co robi |
| --- | --- |
| `;bind list` | wszystkie bindy moda |
| `;bind set <klawisz> <moduł>` | ustawia klawisz; zajętego nie nadpisze |
| `;bind del <moduł>` | usuwa klawisz |
| `;toggle <moduł>` | włącza albo wyłącza moduł |
| `;set <moduł> <ustawienie> <wartość>` | zmienia ustawienie, np. `;set gapple hp 8`; bez wartości pokazuje obecną |
| `;profil zapisz/wczytaj/usun <nazwa>`, `;profil lista` | zestawy ustawień modułów |
| `;profil serwer <nazwa>` | profil wczytywany sam na tym serwerze (`off` wyłącza) |
| `;friend add/del <nick>`, `;friend list` | przyjaciele |
| `;prefix <znak>` | zmienia prefiks |
| `;help` | lista komend |

Wiadomość zaczynająca się od prefiksu nie idzie sama na serwer, także `;)`: nieznaną wysyła dopiero przycisk **[wyślij]** (od 1.23.0). Klawisze: `x`, `f7`, `rshift`, `mysz4`, `num5`, `[`.

**Inne nazwy modułów**: wyszukiwarka w menu i komendy znają też nazwy potoczne i angielskie, np. „Skok z krawędzi” to też `parkour`, `parcour`, `auto parkour` i `edge jump`, a „Wsparcie celowania” to `aim`, `auto aim` i `aimbot`. Polskie znaki, spacje i wielkość liter nie mają znaczenia.

### Shake Client 1.22.0-1.23.0: zapis czatu, podpowiedzi komend i profile
**Zapis czatu** (panel klienta, startuje wyłączony i bez klawisza) zapisuje do plików txt wszystko, co pojawia się na czacie, z datą i godziną. Włączasz raz: działa też po ponownym uruchomieniu gry, aż go wyłączysz.

- Każdy pobyt na serwerze to osobny plik, np. `play.serwer.pl-31-12-2026-1.46-31-12-2026-2.44.txt` (serwer, początek, koniec). Przejście między trybami w sieci serwerów go nie dzieli. Godzina końca przesuwa się w trakcie gry, więc zgadza się też po crashu.
- **Folder** ustawiasz w module, w „Folder: ...”: sama nazwa to folder w folderze gry, działa też pełna ścieżka i `~/czat`. Bez ustawienia jest to `chat` w folderze gry.
- Kody kolorów są usuwane, a dalsze linie jednej wiadomości wcięte. Gdy nie da się pisać, mod powie o tym na czacie. Stare pliki same się nie kasują.
- W plikach są też prywatne wiadomości, więc uważaj, komu je wysyłasz.

**Podpowiedzi po `;`**: lista jak po `/`, z komendami, modułami (także po innych nazwach), wolnymi klawiszami, ustawieniami, nickami i profilami. Tab uzupełnia, strzałki wybierają, Esc chowa. Enter wybiera podpowiedź, a gotową komendę wykonuje.

**Literówki**: `;toggle crystl` odpowie „Chodziło o [Auto crystal]?” i wystarczy kliknąć. Przy nieznanej komendzie, np. `;3`, jest przycisk **[wyślij]**, który wysyła ją jako zwykłą wiadomość. Czat zostaje wtedy otwarty.

**Profile** to ustawienia wszystkich modułów (pliki w `config/pvptricks-profiles`). Nie ma w nich wyglądu menu i HUD, przyjaciół, zapisu czatu ani klawiszy. Po wyjściu z serwera z przypisanym profilem ustawienia zostają takie, jak w nim.

**Zajęty klawisz**: menu ostrzega, czyj jest, a ustawia go dopiero po drugim wciśnięciu. Klawisz wspólny dla dwóch bindów jest w ustawieniach modułu na czerwono.

### Shake Client 1.27.1: celowanie przy Freelooku
Wsparcie celowania i Bridge assist działają teraz także przy włączonym Freelooku. Obracają postać, a kamera krąży dalej tak, jak prowadzi ją mysz. Cel jest wybierany według tego, gdzie patrzy postać, nie kamera, więc możesz obejrzeć się za siebie i postać się nie odwróci. WASD działa względem postaci, więc razem z nią zmienia się kierunek biegu.

### Shake Client 1.27.0: HUD-y do PvP, auto armor, clutch i celownik łuku
Wszystko jest domyślnie wyłączone i bez klawiszy.

**Trzy panele HUD** (przesuwasz i skalujesz je w „Ustaw HUD”):
- *Wytrzymałość zbroi*: ile zostało każdej części, w procentach albo punktach, pionowo lub w rzędzie. Poniżej progu część miga, a raz słychać dźwięk.
- *Panel przeciwnika*: HP, zbroja, przedmioty w rękach, odległość, różnica HP i licznik zużytych totemów.
- *Cooldowny*: ile sekund do następnej perły, wind chargu, tarczy itd.

**Auto armor** zakłada najlepszą zbroję z ekwipunku bez otwierania go, po jednej części. Elytry i rzeczy z klątwą uwiązania nie rusza. Gdy serwer trzy razy z rzędu cofnie zmianę, robi 10 sekund przerwy.

**Clutch blokami** ma dwie części. *Blok pod nogi* przewiduje tor lotu i dostawia blok (albo kilka) od najbliższej ściany. *Miękkie lądowanie* kładzie slime, sypki śnieg, siano, miód, pnącza albo pajęczynę tuż nad ziemią, także w Netherze. Shift wyłącza łapanie, a z mace na hotbarze mod łapie tylko nad pustką.

**Celownik łuku** pokazuje, gdzie wycelować, żeby strzała i cel spotkały się w tym samym miejscu. Zielona kropka znaczy, że trafisz, szara, że coś zasłania tor. Zakłada, że cel biegnie dalej tak samo, więc nagły skręt nadal może cię wykiwać.

**Style kill effectu**: czarna dziura, piorun, lód, supernowa i losowy, obok kwiatu wiśni.

### Shake Client 1.26.0: nowy kill effect
**Wykrywanie.** Serwery PvP potrafią uleczyć albo przenieść pokonanego w tej samej chwili, więc gra nigdy nie widziała u niego 0 HP i efekt się nie odpalał. Teraz zabójstwo liczy się też, gdy serwer napisze o nim na czacie, pasku akcji albo w tytule („ty pokonał X”, „X został zabity przez ty”, „You killed X”), pokaże samą animację śmierci albo ranny przeciwnik nagle zniknie. Trafienia z łuku, spear i wybuchów też są zaliczane. Jedno zabójstwo daje jeden efekt, a seria zeruje się po twojej śmierci.

**Wygląd.** Zamiast cząsteczek Minecrafta własna grafika: na ziemi rozkwita kwiat wiśni, z błysku i słupa światła lecą iskry i płatki, które wirują i kładą się na podłodze. Wszystko liczy karta graficzna jednym rysowaniem na efekt, więc zabójstwo nie obciąża gry setkami cząsteczek z kolizjami.

Przycisk **Pokaż efekt** w ustawieniach modułu odpala go bez zabijania.

### Shake Client 1.25.0: Freelook
**Freelook** („Render”, bez domyślnego klawisza): kamera krąży wokół twojej postaci, a ona dalej patrzy tam, gdzie patrzyła. WASD działa względem postaci, więc możesz biec do przodu i oglądać się za siebie. Celowanie i ciosy też zostają przy postaci, a serwer nie widzi żadnego obrotu. Po wyłączeniu wraca poprzedni widok.

Ustawienie **Klawisz**: *oba* (krótkie kliknięcie włącza na stałe, przytrzymanie działa do puszczenia), *trzymaj* albo *kliknij*. Od 1.27.1 wsparcie celowania i Bridge assist działają także wtedy, gdy kamera krąży.

### Shake Client 1.24.0: triggerbot do PvP 1.8
Triggerbot ma teraz ustawienie **Tryb**:

- **1.9+** (domyślnie): jak dotąd, jeden klik, gdy cios się naładuje.
- **1.8 spam**: gdy celownik jest na przeciwniku, klika cały czas w ustawionym tempie i nie patrzy na naładowanie.
  - **CPS** (1-20): średnia liczba kliknięć na sekundę.
  - **Odstępy** (±0-50%): jak nierówno klika. Po najechaniu menu pokazuje to w milisekundach, np. 12 CPS i ±25% to 63-104 ms. 0 = zawsze równo.
  - Timing krytyków, tarczy i ognia nie wstrzymuje wtedy klików.
- **Tylko z LPM** (oba tryby, domyślnie wyłączone): klika tylko, gdy trzymasz przycisk ataku.

Z czatu: `;set triggerbot tryb 1.8`, `;set triggerbot cps 14`, `;set triggerbot odstępy 30`. Kliknięcia trybu 1.8 liczą się do CPS w panelu keystrokes.

### Proxy: serwer nie widzi twojego IP
Gra łączy się z serwerem przez proxy **SOCKS5**, więc serwer widzi IP proxy zamiast twojego. Przycisk **Proxy** jest w rogu listy serwerów, a w ClickGUI w panelu klienta. Wpisz adres `host:port`, login i hasło (jeśli są), kliknij **Sprawdź proxy** i włącz. Można też wkleić całość naraz: `host:port:login:hasło` albo `socks5://login:hasło@host:port`. Proxy trzeba mieć własne, mod żadnego nie daje.

- Przez proxy idzie **wejście na serwer**, **ping na liście serwerów**, **paczki zasobów serwera** oraz usługi Mojang: **logowanie, skiny i Realms**.
- Gdy proxy nie działa, gra się nie połączy i pokaże powód. Nigdy nie próbuje wtedy wprost. Nie wczytają się też skiny.
- Włączenie działa od następnego wejścia na serwer. Gdy połączenie idzie przez proxy, w liście włączonych na HUD jest „Proxy”.
- Bez proxy idą: sieć lokalna (LAN), zapytania DNS, linki otwierane w przeglądarce, pobieranie i wysyłanie kopii światów Realms oraz to, co robi launcher (np. logowanie do konta Microsoft). Inne mody z własnym połączeniem (np. czat głosowy albo sprawdzanie aktualizacji) też omijają proxy.
- Serwer z `prevent-proxy-connections=true` porównuje IP wejścia z IP logowania w Mojang. Oba idą przez to samo proxy, więc się zgadzają, chyba że proxy zmienia IP przy każdym połączeniu.
- Dane są w `config/pvptricks-proxy.json`, hasło zwykłym tekstem. Nie wysyłaj nikomu tego pliku.

## Budowanie i testy

```
./gradlew build                                  # build/libs/pvptricks-1.27.1.jar (Minecraft 26.3)
./gradlew build -Pminimal                        # build/minimal/libs/pvptricks-minimal-1.27.1.jar
```

**Wersja minimalistyczna** (`-Pminimal`) to ten sam mod bez kosmicznego nieba, kosmicznego tła ClickGUI i kosmicznego menu głównego (nie ma ich też w ustawieniach). ESP nie rysuje tego, co poza ekranem, a tor perły, „Czy doskoczę”, watermark i panele HUD liczą się rzadziej niż co klatkę. Wszystkie pozostałe funkcje i config są wspólne. W `mods` trzymaj tylko jeden z tych dwóch plików. Pliki z `src/minimal` zastępują w tym wariancie pliki o tej samej ścieżce z `src/main`, więc zmianę w takim pliku trzeba zrobić w obu miejscach.

Od 1.19.0 główny kod jest pod Minecraft 26.3 (gra bez zaciemniania, nazwy Mojanga, Loom `net.fabricmc.fabric-loom` bez remapowania). Test w prawdziwym kliencie (`src/gametest`) został przy wersji 1.21.11: `cd legacy/mc1.21.11 && ./gradlew build` buduje tamtą wersję, a opis testów poniżej dotyczy jej.

Shader kosmicznego nieba można sprawdzić bez gry tym samym kompilatorem co 26.3 (shaderc do SPIR-V):

```
java -cp <lwjgl-3.4.3.jar>:<lwjgl-natives>:<lwjgl-shaderc-3.4.3.jar>:<shaderc-natives> tools/ShaderCheck.java <minecraft-26.3.jar> src/main/resources/assets/pvptricks/shaders/core/cosmic_sky.vsh src/main/resources/assets/pvptricks/shaders/core/cosmic_sky.fsh
```

### Testy (wersja 1.21.11)

```
cd legacy/mc1.21.11
xvfb-run -a ./gradlew runClientGameTest          # test w prawdziwym kliencie, bez okna na ekranie
xvfb-run -a ./gradlew runClientGameTest -PtestOnly=shield,kb   # tylko wybrane scenariusze
```

Test (`src/gametest`) odpala klienta z modem w płaskim świecie testowym, klika prawdziwymi klawiszami i mierzy po stronie serwera: kierunek odrzutu, momenty hitów względem ticków ognia, blokowanie tarczą, obrażenia przy swapie, lunge i jego kierunek, krytyki, wyłączanie tarczy toporem, stun slam, wybuch wagonika, wybór kierunku auto przy krawędzi, MLG, ucieczkę na elytrze, double tap, auto mace (z napierśnikiem i wind chargem), spear macing, back stab, wsparcie celowania i przeciąganie paneli HUD myszą. Raport ląduje w `build/run/clientGameTest/pvptricks-test-report.txt`. Scenariusze: `gui`, `hud`, `kb`, `tick`, `shield`, `swap`, `lunge`, `ldir`, `crit`, `axe`, `cart`, `void`, `mlg`, `escape`, `dtap`, `automace`, `spearmace`, `backstab`, `aim`.

Testy tarczy w scenariuszu `axe` biją w serwerowego gracza bez połączenia, bo topór wyłącza tarczę tylko graczom.

Test celowo zwalnia grę do 5 ticków na sekundę. Na wolnym komputerze klatka trwa dłużej niż tick i serwer testowy przestaje wtedy wczytywać chunki.
