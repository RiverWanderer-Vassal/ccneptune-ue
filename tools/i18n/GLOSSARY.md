# Neptune UE glossary: one word per game term

**One voice, one word** (core standard, 31 Dec 2026): this table is the overview. Each language's full list, with the
shared terms, the address form and the words never to use, is `glossary_<lang>.md` beside it; `TRANSLATOR_BRIEF.md` says
how to translate new texts. English is definitive.

Terms shared with the other UE games follow their glossaries (ccnapoleonics-ue `tools/i18n/glossary_<lang>.md`,
ccmedieval-ue, ccancients-ue and ccsamuraibattles-ue `tools/i18n/GLOSSARY.md`). Neptune's own (naval) terms are below.
Card names are those in `<lang>.json` (card.*).

Address: de du · fr vous · es tú · it tu · nl je · pl ty · da du · ja です/ます in sentences, plain log lines and rule notes ·
ko 합니다/십시오 (log lines and rule notes plain -다) · zh 你.

Player text never says server, service, secure dice or Fair Play in any language: the dice are "Online dice".

| English | de | fr | es | it | nl | pl | da | ja | ko | zh |
|---|---|---|---|---|---|---|---|---|---|---|
| ship | Schiff | navire | barco | nave | schip | okręt | skib | 艦 | 함선 | 舰船 |
| ram (verb) | rammen | éperonner | embestir | speronare | rammen | taranować | vædre | 衝角攻撃 | 충각 공격 | 撞击 |
| Ram (die face) | Rammsporn | éperon | espolón | rostro | ram | taran | vædder | 衝角 | 충각 | 撞角 |
| Diekplus | Diekplus | diekplus | diekplus | diekplus | diekplus | diekplus | diekplus | ディエクプルス | 디에크플루스 | 突破 |
| Archers (card) | Bogenschützen | Archers | Arqueros | Arcieri | Boogschutters | Łucznicy | Bueskytter | 弓兵 | 궁수 | 弓手 |
| Reinforced Rams | Verstärkte Rammsporne | Éperons renforcés | Espolones reforzados | Rostri rinforzati | Versterkte rammen | Wzmocnione tarany | Forstærkede væddere | 強化衝角 | 강화 충각 | 加固撞角 |
| Ramming Speed | Rammfahrt | Vitesse d'éperonnage | Velocidad de embestida | Velocità di speronamento | Ramsnelheid | Prędkość taranowania | Vædderfart | 衝角速度 | 충각 속도 | 撞击航速 |
| Neptune's Wrath | Neptuns Zorn | Colère de Neptune | Ira de Neptuno | Ira di Nettuno | Toorn van Neptunus | Gniew Neptuna | Neptuns vrede | ネプトゥーヌスの怒り | 넵투누스의 분노 | 尼普顿之怒 |
| Swell / Squall | Dünung / Bö | Houle / Grain | Marejada / Turbonada | Mare lungo / Burrasca | Deining / Rukwind | Martwa fala / Szkwał | Dønning / Byge | うねり / スコール | 너울 / 돌풍 | 涌浪 / 飑 |
| shoal | Untiefe | haut-fond | bajío | secca | ondiepte | mielizna | grund | 浅瀬 | 모래톱 | 浅滩 |
| island | Insel | île | isla | isola | eiland | wyspa | ø | 島 | 섬 | 岛屿 |
| open sea | offene See | pleine mer | mar abierto | mare aperto | open zee | otwarte morze | åbent hav | 外洋 | 난바다 | 开阔海域 |
| transport | Transporter | transport | transporte | trasporto | transportschip | transportowiec | transportskib | 輸送船 | 수송선 | 运输船 |
| Super Heavy re-roll | Superschwerer Neuwurf | relance super-lourde | repetición superpesada | ritiro superpesante | superzware herworp | przerzut superciężkiego | supertungt omslag | 超重艦の振り直し | 초중형 재굴림 | 超重型重掷 |
| Navarch | Nauarch | navarque | navarca | navarca | navarch | nawarcha | navark | 艦隊長 | 함대장 | 舰队长 |
| fleet | Flotte | flotte | flota | flotta | vloot | flota | flåde | 艦隊 | 함대 | 舰队 |
| Field General | Feldherr | général de terrain | general de campo | generale sul campo | veldheer | generał polowy | feltgeneral | 野戦指揮官 | 야전 사령관 | 战地将军 |
| leader | Anführer | chef | Líder | Generale | aanvoerder | dowódca | leder | 指揮官 | 지휘관 | 将领 |
| Command card | Befehlskarte | carte de commandement | carta de mando | carta Comando | bevelkaart | karta rozkazu | kommandokort | 命令カード | 명령 카드 | 命令卡 |

To translate new keys: `python3 tools/i18n/sync.py`, fill `todo.json`'s keys in each `<lang>.json`, then `check.py`,
`check_coverage.py`, `write_props.py`, and delete `todo.json`.
