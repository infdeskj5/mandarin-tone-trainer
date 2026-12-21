package app.tonetrainer.practice

data class Tip(val id: String, val title: String, val body: String, val modes: Set<Mode> = Mode.entries.toSet())

/** Listening tips shown before practice sessions (and all together in "Dicas"). */
object Tips {
    val all = listOf(
        Tip(
            "contours", "Os quatro tons + o neutro",
            "1º tom: alto e plano (como cantar uma nota sustentada).\n" +
                "2º tom: sobe, do médio ao alto (como \"hein?\").\n" +
                "3º tom: baixo; isolado desce e sobe de novo (214).\n" +
                "4º tom: cai rápido do alto ao baixo (como uma ordem: \"Para!\").\n" +
                "Neutro (轻声): curto e leve, sem contorno próprio.",
        ),
        Tip(
            "half3", "O 3º tom quase nunca sobe",
            "Na fala corrente o 3º tom é \"meio terceiro tom\": fica baixo (21) e só volta a subir quando está isolado ou no fim de uma frase. " +
                "Procure a sensação de voz grave, às vezes rangida (creaky), e não um \"desce-sobe\".",
        ),
        Tip(
            "t2t3", "2º × 3º: a confusão número 1",
            "É o par que mais confunde aprendizes (e até o reconhecimento automático). O 2º tom começa no meio e sobe cedo, terminando alto. " +
                "O 3º fica embaixo por mais tempo: o ponto mais baixo e o rangido vêm no meio da sílaba. Se a sílaba soa \"afundada\", é 3º.",
            setOf(Mode.WORD_TONES, Mode.SYLLABLE_CHOICE, Mode.SENTENCE, Mode.TYPING),
        ),
        Tip(
            "t1t4", "1º × 4º",
            "Os dois começam altos. O 4º cai rápido e é curto (soa enfático); o 1º se mantém estável até o fim. " +
                "Em fala rápida o 4º pode cair só até a metade: preste atenção na direção, não na distância.",
        ),
        Tip(
            "sandhi33", "Sandhi do 3º tom: 3 + 3 → 2 + 3",
            "Quando dois 3º tons se seguem, o primeiro vira 2º: 你好 nǐ hǎo soa ní hǎo; 可以 kěyǐ soa kéyǐ. " +
                "Com três ou mais seguidos, os anteriores também podem virar 2º (我很好 → wó hén hǎo).\n" +
                "Neste app as duas respostas são aceitas: o tom de dicionário (3-3) e o tom que você ouve (2-3).",
        ),
        Tip(
            "bu", "不 bù muda de tom",
            "不 é bù, mas vira bú antes de um 4º tom: 不是 bú shì, 不要 bú yào, 不对 bú duì. " +
                "No meio de perguntas V-不-V fica neutro: 是不是 shì bu shì. O app aceita a forma escrita e a falada.",
        ),
        Tip(
            "yi", "一 yī muda de tom",
            "一 é yī quando isolado, no fim de palavra, em números e ordinais (第一 dì yī). " +
                "Antes de 4º tom vira yí (一个 yí ge, 一样 yíyàng); antes de 1º, 2º e 3º vira yì (一天 yìtiān, 一起 yìqǐ).",
        ),
        Tip(
            "neutral", "轻声: o tom neutro",
            "Sílabas neutras são curtas, fracas e não têm contorno próprio. Sua altura depende do tom anterior:\n" +
                "• depois do 1º: meio-baixa (妈妈 māma)\n• depois do 2º: média (朋友 péngyou)\n" +
                "• depois do 3º: mais alta (我们 wǒmen, 椅子 yǐzi)\n• depois do 4º: bem baixa (爸爸 bàba)\n" +
                "Ficam neutras: partículas (了 吗 呢 吧 的 得 着), sufixos (子 头 们), reduplicações (看看, 谢谢) e a 2ª sílaba de muitas palavras comuns. " +
                "Às vezes o neutro muda o sentido: 东西 dōngxī (leste e oeste) × 东西 dōngxi (coisa).",
        ),
        Tip(
            "neutral-listen", "Como ouvir o neutro",
            "Não procure uma melodia: o neutro não tem uma. Preste atenção em três coisas:\n" +
                "• duração: a sílaba neutra dura mais ou menos metade das outras;\n" +
                "• força: é mais fraca, quase \"engolida\";\n" +
                "• altura: é decidida pela sílaba anterior (baixa depois do 1º, 2º e 4º; mais alta depois do 3º).\n" +
                "Ouça a palavra inteira, não a última sílaba sozinha. Um neutro nunca começa uma palavra.",
            setOf(Mode.NEUTRAL),
        ),
        Tip(
            "neutral-optional", "Neutro obrigatório e opcional",
            "Partículas (的 了 吗 呢 吧), sufixos (子 头 们 么), reduplicações (妈妈, 看看) e palavras em que o neutro muda o sentido " +
                "(东西 dōngxi \"coisa\" × dōngxī \"leste e oeste\") são sempre neutras.\n" +
                "Em muitas outras o neutro é opcional: no norte da China se diz shūji, shìqing, shàngbian; em fala cuidadosa, no sul e em Taiwan, " +
                "shūjì, shìqíng, shàngbiān. Gravações de dicionário costumam usar o tom cheio. Por isso o app aceita as duas formas nessas palavras " +
                "(dá para desligar nas configurações) e este treino usa só palavras de neutro obrigatório.",
            setOf(Mode.NEUTRAL, Mode.WORD_TONES, Mode.SYLLABLE_CHOICE, Mode.TYPING, Mode.SRS),
        ),
        Tip(
            "melody", "Dissílabos são melodias",
            "Uma palavra de duas sílabas tem 20 combinações de tons. Em vez de analisar cada sílaba separadamente, memorize a \"melodia\" inteira: " +
                "电话 (4-4) soa como dois degraus descendo; 中国 (1-2) é plano e depois sobe. Isso é mais rápido em fala real.",
            setOf(Mode.WORD_TONES, Mode.SYLLABLE_CHOICE, Mode.SRS, Mode.TYPING),
        ),
        Tip(
            "voices", "Muitas vozes = audição mais robusta",
            "Pesquisas de treinamento fonético de alta variabilidade (HVPT, Wang et al. 1999; Logan et al. 1991) mostram que ouvir os mesmos contrastes em vozes " +
                "diferentes transfere melhor para conversas reais do que ouvir sempre a mesma pessoa. Por isso o app alterna os falantes. " +
                "Uma voz grave tem tons em outra faixa: compare cada sílaba com a voz da própria pessoa, não com uma nota fixa.",
        ),
        Tip(
            "relative", "Tons são relativos",
            "Não existe uma \"nota\" do 1º tom: cada pessoa tem sua faixa, e a entonação da frase desloca tudo. " +
                "Compare uma sílaba com as vizinhas. Perguntas não mudam os tons: 吗 ma no fim é neutro.",
            setOf(Mode.SENTENCE),
        ),
        Tip(
            "sentence", "Ouvindo frases",
            "1) Ouça a frase inteira sem tentar responder. 2) Conte as sílabas. 3) Ache os 3º tons (os pontos mais graves) e os 4º (quedas fortes). " +
                "4) Use as dicas só depois de tentar: o esforço de recuperar a informação é o que fixa o aprendizado (\"desirable difficulties\", Bjork).",
            setOf(Mode.SENTENCE),
        ),
        Tip(
            "nng", "-n × -ng (shen × sheng)",
            "Em -n a língua toca atrás dos dentes de cima e a vogal soa mais \"aberta/frontal\". Em -ng a língua recua (como em \"ângulo\" sem o g) " +
                "e a vogal fica mais \"escura\": -eng soa quase como \"âng\", -ing quase \"ieng\". Preste atenção na vogal, não só no final.",
            setOf(Mode.MINIMAL_PAIRS),
        ),
        Tip(
            "aspiration", "b × p, d × t, g × k: é o sopro",
            "Em mandarim, b/d/g NÃO são sonoros como em português: são p/t/k sem sopro. Já p/t/k têm um sopro forte (aspiração). " +
                "Coloque a mão na frente da boca: 怕 pà sopra, 爸 bà não. O mesmo vale para z × c, zh × ch e j × q.",
            setOf(Mode.MINIMAL_PAIRS),
        ),
        Tip(
            "retroflex", "zh ch sh r × z c s × j q x",
            "zh/ch/sh/r: ponta da língua curvada para trás (retroflexa), som \"oco\". z/c/s: ponta da língua nos dentes, som \"sibilante\" fino. " +
                "j/q/x: dorso da língua no palato, som \"chiado suave\", sempre antes de i ou ü.",
            setOf(Mode.MINIMAL_PAIRS),
        ),
        Tip(
            "uv", "u × ü",
            "Só existe contraste depois de l e n: lù (路) × lǜ (绿), nǔ × nǚ (女). Para o ü, diga \"i\" e arredonde os lábios como para \"u\". " +
                "Depois de j, q, x e y, o u escrito é sempre ü (ju = jü).",
            setOf(Mode.MINIMAL_PAIRS),
        ),
        Tip(
            "erhua", "儿化 (erhua)",
            "No norte (e em Pequim) muitas palavras ganham um -r final: 一点儿 yìdiǎnr, 哪儿 nǎr, 玩儿 wánr. " +
                "O 儿 não é uma sílaba à parte: ele colore a anterior, que mantém seu tom.",
        ),
        Tip(
            "typing", "Digitando pinyin",
            "Digite as letras de uma sílaba (ex.: \"sheng\") e toque na opção com o tom certo, ou termine a sílaba com o número do tom (\"sheng1\"). " +
                "Use \"v\" para ü (lv4 = lǜ). Para o tom neutro, use 5 (ma5).",
            setOf(Mode.TYPING),
        ),
        Tip(
            "srs", "Por que repetição espaçada funciona",
            "Revisar no momento em que você está quase esquecendo (efeito de espaçamento, Ebbinghaus; Cepeda et al. 2006) e tentar lembrar antes de ver a resposta " +
                "(prática de recuperação, Roediger & Karpicke 2006) fixam a memória muito mais do que reler. O app usa o algoritmo FSRS para escolher o melhor dia de cada revisão. " +
                "Tente lembrar o tom antes de ouvir; só ouça se errar ou não souber.",
            setOf(Mode.SRS),
        ),
        Tip(
            "habits", "Pouco e todo dia",
            "Sessões curtas e diárias rendem mais do que maratonas: o sono consolida o que foi praticado. Errar faz parte — o app volta a perguntar " +
                "os itens errados mais adiante na mesma sessão e dá mais peso às combinações de tons em que você erra mais.",
        ),
        Tip(
            "shadow", "Fale junto (shadowing)",
            "Depois de cada resposta, repita a palavra em voz alta imitando a melodia. Produzir os tons ajuda a percebê-los, e vice-versa.",
        ),
    )

    fun forMode(mode: Mode) = all.filter { mode in it.modes }
}
