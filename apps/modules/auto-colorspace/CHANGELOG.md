# Auto colour space for Lumen OS (Store module)

- 1.2: found and written up by a tester with the log of a TITAN Noir Max.
  - Auto works in game mode, where Lumen Core says that the game menu of the projector's own stock has the colour space (X50 Ultra, TITAN
    Noir, the RS30 Flagship line). The vendor keeps a value of its own for the game mode, so the one of the film stays as it is. On the
    Z9X and the Z9X HB, and with a Lumen OS before Core level 19, Auto stays out of a game as before.
  - An SDR source that changes only its colour space is followed: the projector sends no event then, so Auto looks at the label alone
    every 10 seconds, one short call, only while an HDMI input is on screen in SDR and follows its label. The picture is right
    after 6 to 16 seconds. It needs Core level 19 too.
  - A colour space picked by hand still turns Auto off for that picture mode, and now a line under the switch says so.
  - A write that nobody could see, because the user left the input at that moment, was taken for a refusal. The user's own colour space
    of that input was not remembered then and did not come back when Auto was switched off. It comes back whether that write landed or not.
  - Nothing is decided while the signal is gone. With BT.2020 on screen a pause of more than 5 seconds could have written BT.709.
  - After a refused write the next signal event counts again. Before, the same value was closed for 30 seconds, longer than the checks
    of that event. Only an event within 5 seconds behind the write does not repeat it: it may be the projector's own reload.
- 1.1: with the switch off every input, picture mode and HDR type gets the colour space back that the user had there, the
  one on screen at once and the others as soon as they come on screen. Before, only the one on screen did, and the others
  kept what Auto had chosen. The line "Auto (BT.2020)" goes away wherever Auto decides nothing: on an input with an own
  choice, in a game, in the built-in player. And the choice of an input stays: when that input came on screen again, the
  module took its own update of the row for a pick of the user, and Native was back to Auto a moment later.
- 1.0: the colour space of the HDMI input follows the label of the source. Never in the Store.

## What the Store says about 1.2

| language | text |
|---|---|
| en | Auto now works in game mode too, and it notices an SDR source that changes only its color space. Both need a newer Lumen OS (Core 19) on the X50 Ultra, TITAN Noir or RS30 Flagship line. A line under the switch says when Auto is off because you picked a color space by hand. Auto waits while the signal is gone. Checked by tests, not on a projector yet. |
| ar | يعمل الوضع التلقائي الآن في وضع الألعاب أيضًا، ويلاحظ مصدر SDR الذي يغيّر مساحة الألوان وحدها. يحتاج كلاهما إلى إصدار أحدث من Lumen OS (Core 19) على X50 Ultra أو TITAN Noir أو فئة RS30 Flagship. يظهر سطر تحت المفتاح عندما يتوقف لأنك اخترت مساحة الألوان يدويًا. وينتظر ما دامت الإشارة منقطعة. تم التحقق بالاختبارات، وليس على جهاز عرض بعد. |
| be | Аўта цяпер працуе і ў гульнявым рэжыме, а таксама заўважае крыніцу SDR, якая мяняе толькі каляровую прастору. Для абодвух патрэбна навейшая Lumen OS (Core 19) на X50 Ultra, TITAN Noir ці лінейцы RS30 Flagship. Радок пад выключальнікам кажа, калі Аўта выключана, бо вы выбралі прастору ўручную. Пакуль сігналу няма, Аўта чакае. Праверана тэстамі, на праектары яшчэ не. |
| de | Auto arbeitet jetzt auch im Spielmodus und bemerkt eine SDR-Quelle, die nur ihren Farbraum wechselt. Beides braucht ein neueres Lumen OS (Core 19) auf X50 Ultra, TITAN Noir oder der RS30-Flagship-Reihe. Eine Zeile unter dem Schalter sagt, wenn Auto aus ist, weil Sie den Farbraum von Hand gewählt haben. Ohne Signal wartet Auto. Durch Tests geprüft, noch nicht am Projektor. |
| es | Auto funciona ahora también en el modo de juego y nota cuando una fuente SDR cambia solo su espacio de color. Ambas cosas necesitan un Lumen OS más nuevo (Core 19) en X50 Ultra, TITAN Noir o la línea RS30 Flagship. Una línea bajo el interruptor avisa si Auto está desactivado porque usted eligió el espacio a mano. Sin señal, Auto espera. Comprobado con pruebas, aún no en un proyector. |
| fr | Auto fonctionne aussi en mode jeu et remarque une source SDR qui ne change que son espace colorimétrique. Les deux demandent un Lumen OS plus récent (Core 19) sur X50 Ultra, TITAN Noir ou la gamme RS30 Flagship. Une ligne sous l'interrupteur indique quand Auto est arrêté parce que vous avez choisi l'espace à la main. Sans signal, Auto attend. Vérifié par des tests, pas encore sur un projecteur. |
| it | Auto ora funziona anche in modalità gioco e nota una sorgente SDR che cambia solo lo spazio colore. Entrambe le cose richiedono un Lumen OS più recente (Core 19) su X50 Ultra, TITAN Noir o la linea RS30 Flagship. Una riga sotto l'interruttore dice quando Auto è disattivato perché hai scelto lo spazio a mano. Senza segnale Auto aspetta. Verificato con test, non ancora su un proiettore. |
| ja | 自動がゲームモードでも働き、色空間だけを変えるSDRソースにも気づくようになりました。どちらもX50 Ultra、TITAN Noir、RS30 Flagshipシリーズの新しいLumen OS（Core 19）が必要です。色空間を手動で選んだために自動がオフのときは、スイッチの下に表示されます。信号がない間は待機します。テストで確認済みですが、プロジェクターではまだ試していません。 |
| kk | Авто енді ойын режимінде де жұмыс істейді және тек түс кеңістігін ауыстырған SDR көзін байқайды. Екеуіне де X50 Ultra, TITAN Noir немесе RS30 Flagship желісінде жаңарақ Lumen OS (Core 19) керек. Түс кеңістігін қолмен таңдағандықтан Авто өшірулі болса, қосқыштың астындағы жол соны айтады. Сигнал жоқ кезде Авто күтеді. Тесттермен тексерілді, проекторда әлі жоқ. |
| ko | 자동이 이제 게임 모드에서도 작동하고, 색 공간만 바꾸는 SDR 소스도 알아챕니다. 둘 다 X50 Ultra, TITAN Noir, RS30 Flagship 제품군의 새 Lumen OS(Core 19)가 필요합니다. 색 공간을 직접 골라 자동이 꺼져 있으면 스위치 아래에 표시됩니다. 신호가 없는 동안에는 기다립니다. 테스트로 확인했으며 아직 프로젝터에서는 확인하지 않았습니다. |
| pl | Auto działa teraz także w trybie gry i zauważa źródło SDR, które zmienia tylko przestrzeń barw. Jedno i drugie wymaga nowszego Lumen OS (Core 19) na X50 Ultra, TITAN Noir lub linii RS30 Flagship. Wiersz pod przełącznikiem mówi, gdy Auto jest wyłączone, bo przestrzeń wybrano ręcznie. Bez sygnału Auto czeka. Sprawdzone testami, jeszcze nie na projektorze. |
| pt | O Auto funciona agora também no modo de jogo e nota uma fonte SDR que muda só o espaço de cor. Ambos precisam de um Lumen OS mais recente (Core 19) no X50 Ultra, TITAN Noir ou na linha RS30 Flagship. Uma linha sob o interruptor diz quando o Auto está desligado por ter escolhido o espaço à mão. Sem sinal, o Auto espera. Verificado por testes, ainda não num projetor. |
| pt-BR | O Auto agora funciona também no modo de jogo e percebe uma fonte SDR que muda só o espaço de cor. As duas coisas precisam de um Lumen OS mais novo (Core 19) no X50 Ultra, TITAN Noir ou na linha RS30 Flagship. Uma linha sob a chave avisa quando o Auto está desligado porque você escolheu o espaço manualmente. Sem sinal, o Auto espera. Verificado por testes, ainda não em um projetor. |
| ru | Авто теперь работает и в игровом режиме и замечает источник SDR, который меняет только цветовое пространство. Для этого нужна более новая Lumen OS (Core 19) на X50 Ultra, TITAN Noir или линейке RS30 Flagship. Строка под переключателем сообщает, что Авто выключено, если вы выбрали пространство вручную. Пока сигнала нет, Авто ждёт. Проверено тестами, на проекторе ещё нет. |
| tr | Otomatik artık oyun modunda da çalışıyor ve yalnızca renk uzayını değiştiren SDR kaynağını fark ediyor. İkisi de X50 Ultra, TITAN Noir veya RS30 Flagship serisinde daha yeni bir Lumen OS (Core 19) ister. Renk uzayını elle seçtiğiniz için kapalıysa anahtarın altındaki satır bunu söyler. Sinyal yokken bekler. Testlerle denetlendi, henüz projektörde değil. |
| uk | Авто тепер працює і в ігровому режимі та помічає джерело SDR, яке змінює лише колірний простір. Для цього потрібна новіша Lumen OS (Core 19) на X50 Ultra, TITAN Noir або лінійці RS30 Flagship. Рядок під перемикачем повідомляє, що Авто вимкнено, якщо ви вибрали простір вручну. Поки сигналу немає, Авто чекає. Перевірено тестами, на проєкторі ще ні. |
| zh-CN | 自动功能现在也可在游戏模式下工作，并能发现只改变色彩空间的 SDR 信号源。两者都需要 X50 Ultra、TITAN Noir 或 RS30 Flagship 系列上较新的 Lumen OS（Core 19）。如果因您手动选择了色彩空间而停用，开关下方会有提示。信号中断时会等待。已通过测试验证，尚未在投影仪上验证。 |
| zh-TW | 自動功能現在也可在遊戲模式下運作，並能發現只改變色彩空間的 SDR 訊號源。兩者都需要 X50 Ultra、TITAN Noir 或 RS30 Flagship 系列上較新的 Lumen OS（Core 19）。如果因您手動選擇了色彩空間而停用，開關下方會有提示。訊號中斷時會等待。已通過測試驗證，尚未在投影機上驗證。 |
