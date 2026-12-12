/*
 * GreetBehavior.java: o gesto da Saudação (Fase 6, evento 10): aceno, agachos, escudo e fala.
 *
 * O QUE O JNPC FAZ (decisões do usuário, 2026-12-11; PROXIMOS_PASSOS.md, evento 10), em
 * events.greeting_pause_seconds (3 s):
 *  - para e olha para o jogador saudado (a cada tick, para acompanhar quem anda);
 *  - faz de events.greeting_min_crouches a greeting_max_crouches agachos (2 a 6, sorteados), em momentos
 *    sorteados, como um jogador que cumprimenta agachando;
 *  - dá WAVES acenos (balança o braço) no meio dos agachos;
 *  - com um escudo numa das mãos, levanta e abaixa o escudo em momentos sorteados, como os agachos;
 *  - no fim diz a fala (greeting, greeting_again ou greeting_reply do jnpc_messages) aos jogadores reais a
 *    até events.greeting_hear_distance blocos, no formato de chat de jogador.
 * No modo ENCARAR (jogador agachado), só olha para o jogador por events.greeting_stare_seconds (5 s).
 *
 * POR QUE NÃO É UM JnpcBehavior: a regra é "volta à MESMA tarefa, de onde parou". Por isso o gesto roda POR
 * CIMA do comportamento atual, como o combate (JnpcBrain.tick): enquanto ele dura, o comportamento só não
 * é chamado; quando acaba, o comportamento volta a rodar do ponto em que estava. Nada é trocado.
 *
 * INTERRUPÇÃO: se uma luta, uma poção ou uma fuga assumir o tick, o cérebro chama {@link #cancel} (levanta,
 * abaixa o escudo) e o gesto acaba sem a fala. A saudação já contou (Greeting marca tudo no começo).
 *
 * CONEXÕES: criado pela Greeting (pacote event), que o entrega ao JnpcBrain.startGreeting; o JnpcBrain.tick
 * chama {@link #tick} a cada tick.
 */
package dev.imstillhere.ai;

import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.event.Greeting;
import dev.imstillhere.jnpc.JnpcMessages;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.Nullable;

/**
 * O gesto da Saudação, rodando por cima do comportamento atual do JNPC.
 */
public class GreetBehavior {

	/** Quantos acenos (balançar o braço) o JNPC dá (decisão do usuário, 2026-12-11: 2 acenos). */
	private static final int WAVES = 2;

	/** Quantos ticks o JNPC fica agachado em cada agacho (3 ticks = 0,15 s, um agacho rápido de jogador). */
	private static final int CROUCH_TICKS = 3;

	/**
	 * A "vaga" de cada agacho, em ticks: agachar (CROUCH_TICKS) e ficar de pé um pouco antes do próximo. Com 6,
	 * cabem 6 agachos em ~2 s. Se a pausa for curta demais para o número sorteado, saem menos agachos.
	 */
	private static final int CROUCH_SLOT_TICKS = 6;

	/** Ticks antes do primeiro agacho (o JNPC primeiro para e vira o rosto). */
	private static final int START_DELAY_TICKS = 4;

	/** Ticks do fim reservados para a fala (sem agacho nessa parte). */
	private static final int SPEECH_TICKS_BEFORE_END = 6;

	/** Quantas vezes, no máximo, o escudo sobe durante o gesto (sorteado de 1 até isto). */
	private static final int MAX_SHIELD_RAISES = 3;

	/** Quantos ticks o escudo fica levantado em cada subida. */
	private static final int SHIELD_RAISE_TICKS = 8;

	/** O tipo do gesto. */
	private final Greeting.Kind kind;

	/** O jogador saudado (ou encarado). */
	private final UUID target;

	/** O motivo da fala no jnpc_messages, ou {@code null} = sem fala (encarar). */
	private final @Nullable String messageKey;

	/** Quantos ticks o gesto dura. */
	private final int totalTicks;

	/** Os ticks (contados do começo) em que o JNPC agacha. */
	private final Set<Integer> crouchStarts = new HashSet<>();

	/** Os ticks em que o JNPC acena. */
	private final Set<Integer> waveTicks = new HashSet<>();

	/** Os ticks em que o escudo sobe. */
	private final Set<Integer> shieldStarts = new HashSet<>();

	/** A mão com o escudo, ou {@code null} se o JNPC não tem escudo nas mãos. */
	private final @Nullable InteractionHand shieldHand;

	/** Ticks já passados. */
	private int ticks;

	/** Até que tick o JNPC fica agachado (-1 = de pé). */
	private int crouchUntil = -1;

	/** Até que tick o escudo fica levantado (-1 = abaixado). */
	private int shieldUntil = -1;

	/** Se a fala já foi dita. */
	private boolean spoke;

	/**
	 * Monta o gesto, já com os momentos dos agachos, dos acenos e do escudo sorteados.
	 *
	 * @param jnpc       o JNPC (dá o sorteio e as mãos)
	 * @param kind       o tipo (FIRST, AGAIN, REPLY ou STARE)
	 * @param target     o UUID do jogador
	 * @param messageKey o motivo da fala, ou {@code null} para encarar
	 */
	public GreetBehavior(JnpcPlayer jnpc, Greeting.Kind kind, UUID target, @Nullable String messageKey) {
		this.kind = kind;
		this.target = target;
		this.messageKey = messageKey;
		if (kind == Greeting.Kind.STARE) {
			this.totalTicks = Math.max(1, (int) Math.round(ImStillHereConfig.EVENTS_GREETING_STARE_SECONDS.get() * 20.0));
			this.shieldHand = null;
			return;
		}
		this.totalTicks = Math.max(20, (int) Math.round(ImStillHereConfig.EVENTS_GREETING_PAUSE_SECONDS.get() * 20.0));
		RandomSource random = jnpc.getRandom();
		// Agachos: as vagas cabem entre o começo e a parte da fala; sorteia quais vagas usar.
		int min = ImStillHereConfig.EVENTS_GREETING_MIN_CROUCHES.get();
		int max = Math.max(min, ImStillHereConfig.EVENTS_GREETING_MAX_CROUCHES.get());
		int wanted = min + random.nextInt(max - min + 1);
		int slots = Math.max(0, (this.totalTicks - START_DELAY_TICKS - SPEECH_TICKS_BEFORE_END) / CROUCH_SLOT_TICKS);
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < slots; i++) {
			order.add(i);
		}
		Collections.shuffle(order, new java.util.Random(random.nextLong()));
		for (int i = 0; i < Math.min(wanted, slots); i++) {
			this.crouchStarts.add(START_DELAY_TICKS + order.get(i) * CROUCH_SLOT_TICKS);
		}
		// Acenos: espalhados pela parte do meio (um terço e dois terços do gesto, com um pouco de sorteio).
		for (int i = 1; i <= WAVES; i++) {
			int base = this.totalTicks * i / (WAVES + 1);
			this.waveTicks.add(Math.max(START_DELAY_TICKS, base + random.nextInt(5) - 2));
		}
		// Escudo: qualquer item com BLOCKS_ATTACKS (o "bloqueia golpes" da 26.1.2, também de mods), em qualquer mão.
		this.shieldHand = jnpc.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS) ? InteractionHand.OFF_HAND
				: jnpc.getMainHandItem().has(DataComponents.BLOCKS_ATTACKS) ? InteractionHand.MAIN_HAND : null;
		if (this.shieldHand != null) {
			int raises = 1 + random.nextInt(MAX_SHIELD_RAISES);
			int room = Math.max(1, this.totalTicks - START_DELAY_TICKS - SPEECH_TICKS_BEFORE_END - SHIELD_RAISE_TICKS);
			for (int i = 0; i < raises; i++) {
				this.shieldStarts.add(START_DELAY_TICKS + random.nextInt(room));
			}
		}
	}

	/**
	 * Diz se este gesto é só a encarada (jogador agachado).
	 *
	 * @return {@code true} no modo encarar
	 */
	public boolean isStare() {
		return this.kind == Greeting.Kind.STARE;
	}

	/**
	 * Roda um tick do gesto. Chamado pelo JnpcBrain.tick quando nada mais assumiu o tick.
	 *
	 * @param brain o cérebro
	 * @return {@code true} enquanto o gesto continua; {@code false} quando acabou (já limpo)
	 */
	public boolean tick(JnpcBrain brain) {
		JnpcPlayer jnpc = brain.jnpc();
		ServerPlayer player = jnpc.level().getServer().getPlayerList().getPlayer(this.target);
		if (player == null || player.level() != jnpc.level()) {
			this.cancel(jnpc); // o jogador saiu ou trocou de dimensão: não há para quem acenar
			return false;
		}
		jnpc.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
		if (this.crouchStarts.contains(this.ticks)) {
			this.crouchUntil = this.ticks + CROUCH_TICKS;
		}
		jnpc.setShiftKeyDown(this.ticks < this.crouchUntil);
		if (this.waveTicks.contains(this.ticks)) {
			jnpc.swing(InteractionHand.MAIN_HAND, true);
		}
		this.tickShield(jnpc);
		if (!this.spoke && this.messageKey != null && this.ticks >= this.totalTicks - SPEECH_TICKS_BEFORE_END) {
			this.spoke = true;
			this.speak(jnpc, player);
		}
		this.ticks++;
		if (this.ticks >= this.totalTicks) {
			this.cancel(jnpc);
			return false;
		}
		return true;
	}

	/**
	 * Levanta e abaixa o escudo nos momentos sorteados. "Levantar" = começar a usar o item, como segurar o botão
	 * direito (o mesmo que o combate faz em JnpcCombat.setShield).
	 *
	 * @param jnpc o JNPC
	 */
	private void tickShield(JnpcPlayer jnpc) {
		if (this.shieldHand == null) {
			return;
		}
		if (this.shieldStarts.contains(this.ticks)) {
			this.shieldUntil = this.ticks + SHIELD_RAISE_TICKS;
		}
		boolean raised = this.ticks < this.shieldUntil;
		boolean using = jnpc.isUsingItem() && jnpc.getUsedItemHand() == this.shieldHand;
		if (raised && !jnpc.isUsingItem()) {
			jnpc.startUsingItem(this.shieldHand);
		} else if (!raised && using) {
			jnpc.stopUsingItem();
		}
	}

	/**
	 * A fala, no formato de chat de jogador ("&lt;nome&gt; texto"), para os jogadores reais a até
	 * events.greeting_hear_distance blocos. Lacuna {player}: o nome de quem foi saudado. Sem frase no
	 * datapack, o JNPC fica calado (só acena).
	 *
	 * @param jnpc   o JNPC
	 * @param player o jogador saudado
	 */
	private void speak(JnpcPlayer jnpc, ServerPlayer player) {
		String text = JnpcMessages.pick(this.messageKey, jnpc.getRandom(), jnpc.getPlainTextName());
		if (text == null) {
			return;
		}
		text = text.replace(JnpcMessages.PLAYER_PLACEHOLDER, player.getPlainTextName());
		Component line = Component.literal("<" + jnpc.getPlainTextName() + "> " + text);
		double limit = ImStillHereConfig.EVENTS_GREETING_HEAR_DISTANCE.get();
		for (ServerPlayer other : jnpc.level().players()) {
			if (!(other instanceof JnpcPlayer) && other.distanceToSqr(jnpc) <= limit * limit) {
				other.sendSystemMessage(line);
			}
		}
	}

	/**
	 * Acaba o gesto: o JNPC levanta e abaixa o escudo. Chamado no fim normal e quando uma luta interrompe.
	 *
	 * @param jnpc o JNPC
	 */
	public void cancel(JnpcPlayer jnpc) {
		jnpc.setShiftKeyDown(false);
		if (this.shieldHand != null && jnpc.isUsingItem() && jnpc.getUsedItemHand() == this.shieldHand) {
			jnpc.stopUsingItem();
		}
	}

	/**
	 * Texto curto do que o JNPC está fazendo, para o /ish list e o radar.
	 *
	 * @param jnpc o JNPC (para achar o nome do jogador)
	 * @return a descrição
	 */
	public String describe(JnpcPlayer jnpc) {
		ServerPlayer player = jnpc.level().getServer().getPlayerList().getPlayer(this.target);
		String name = player != null ? player.getPlainTextName() : "alguém";
		return this.kind == Greeting.Kind.STARE ? "encarando " + name : "cumprimentando " + name;
	}
}
