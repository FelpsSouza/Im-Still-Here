/*
 * SosCelebration.java: a comemoração do JNPC depois de um Pedido de Socorro vencido (Fase 6, evento 1).
 *
 * POR QUE EXISTE (pedido do usuário, 2026-12-10; valores de 2026-12-28): ao vencer a emboscada, o JNPC voltava
 * ao trabalho no mesmo instante e, na situação B, sumia na frente de quem o ajudou. Agora ele:
 *  1. comemora por events.sos_celebrate_seconds (4 s): olha para o ajudante mais perto, dá 3 saltos agachando,
 *     toca o chifre (se tiver; não se gasta) e solta de 1 a 3 foguetes sorteados (ou os que tiver; se gastam);
 *     no fim balança o braço e agradece no chat (motivo sos_thanks do jnpc_messages);
 *  2. fica parado, olhando para o ajudante, por events.sos_celebrate_wait_seconds (3 s);
 *  3. só então segue: volta à tarefa (situação A) ou vira dados no lugar de antes (situação B).
 *
 * COMO RODA: por cima do comportamento atual, como o gesto da Saudação (GreetBehavior): a tarefa não é trocada,
 * só espera. Enquanto isso, o JnpcManager segura na fila o pedido de viagem (JnpcBrain.isCelebratingSos).
 *
 * INTERRUPÇÃO: um monstro que chega no meio faz o combate assumir o tick (JnpcBrain.tick) e a comemoração
 * espera, com o relógio dela parado. Isso também cobre o instante depois da última morte, em que o JNPC ainda
 * abaixa o escudo ou joga uma poção de cura. Passado MAX_INTERRUPTION_TICKS além da duração, ela acaba na hora
 * e o agradecimento sai mesmo assim: o ajudante sempre é agradecido, e a viagem nunca fica presa.
 *
 * CONEXÕES: criado pelo SosEvents.succeed; guardado e rodado pelo JnpcBrain; usa o CelebrationMoves (gestos) e
 * o SosEvents.thank (a fala). Não é um evento novo: não conta no teto nem tem cooldown.
 */
package dev.imstillhere.ai;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.event.SosEvents;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.Nullable;

/**
 * A comemoração do Pedido de Socorro vencido e a pequena espera depois dela.
 */
public final class SosCelebration {

	/** Distância máxima (blocos) de um ajudante para haver comemoração: até onde o foguete chega ao cliente. */
	private static final double HELPER_DISTANCE = 64.0;

	/** Quanto tempo a mais (ticks) uma luta no meio pode atrasar a comemoração (200 = 10 s). */
	private static final int MAX_INTERRUPTION_TICKS = 200;

	/** Os ajudantes (quem recebe o agradecimento). */
	private final List<UUID> helpers;

	/** Quantos ticks dura a parte da festa. */
	private final int celebrateTicks;

	/** Quantos ticks dura tudo: a festa e a espera parado. */
	private final int totalTicks;

	/** Os saltos, o chifre e os foguetes. */
	private final CelebrationMoves moves;

	/** Relógio do mundo no começo, para o limite das interrupções. */
	private final long startGameTime;

	/** Ticks já comemorados (não conta o tempo de luta). */
	private int ticks;

	/** O agradecimento já saiu. */
	private boolean thanked;

	/**
	 * Prepara a comemoração, já com a quantidade de foguetes sorteada.
	 *
	 * @param jnpc    o JNPC
	 * @param helpers os ajudantes do pedido
	 */
	public SosCelebration(JnpcPlayer jnpc, List<UUID> helpers) {
		this.helpers = List.copyOf(helpers);
		this.celebrateTicks = (int) Math.round(ImStillHereConfig.EVENTS_SOS_CELEBRATE_SECONDS.get() * 20.0);
		this.totalTicks = this.celebrateTicks + (int) Math.round(ImStillHereConfig.EVENTS_SOS_CELEBRATE_WAIT_SECONDS.get() * 20.0);
		// O host pode ter posto o mínimo acima do máximo: vale o menor como mínimo (igual ao número de monstros).
		int a = ImStillHereConfig.EVENTS_SOS_CELEBRATE_MIN_ROCKETS.get();
		int b = ImStillHereConfig.EVENTS_SOS_CELEBRATE_MAX_ROCKETS.get();
		int rockets = jnpc.getRandom().nextIntBetweenInclusive(Math.min(a, b), Math.max(a, b));
		this.moves = new CelebrationMoves(this.celebrateTicks, rockets, "distress call celebration");
		this.startGameTime = jnpc.level().getGameTime();
	}

	/**
	 * Diz se há comemoração para este fim de pedido: ligada na config e com um ajudante perto para vê-la.
	 *
	 * @param jnpc    o JNPC (no mundo)
	 * @param helpers os ajudantes
	 * @return {@code true} se ele deve comemorar
	 */
	public static boolean canCelebrate(JnpcPlayer jnpc, List<UUID> helpers) {
		return ImStillHereConfig.EVENTS_SOS_CELEBRATE_SECONDS.get() > 0.0 && nearestHelper(jnpc, helpers) != null;
	}

	/**
	 * O ajudante real mais perto do JNPC, na mesma dimensão e a até {@link #HELPER_DISTANCE} blocos.
	 *
	 * @param jnpc    o JNPC
	 * @param helpers os ajudantes
	 * @return o jogador, ou {@code null} se nenhum está perto
	 */
	private static @Nullable ServerPlayer nearestHelper(JnpcPlayer jnpc, List<UUID> helpers) {
		ServerPlayer best = null;
		double bestDistance = HELPER_DISTANCE * HELPER_DISTANCE;
		for (ServerPlayer player : jnpc.serverLevel().players()) {
			double distance = player.distanceToSqr(jnpc);
			if (!(player instanceof JnpcPlayer) && helpers.contains(player.getUUID()) && distance <= bestDistance) {
				best = player;
				bestDistance = distance;
			}
		}
		return best;
	}

	/**
	 * Um tick da comemoração. Chamado pelo JnpcBrain.tick quando nem fuga, nem poção, nem luta assumiram.
	 *
	 * @param brain o cérebro
	 * @return {@code true} enquanto continua; {@code false} quando acabou (já limpo)
	 */
	boolean tick(JnpcBrain brain) {
		JnpcPlayer jnpc = brain.jnpc();
		if (this.isOverdue(jnpc)) {
			this.finish(jnpc);
			return false;
		}
		this.ticks++;
		ServerPlayer helper = nearestHelper(jnpc, this.helpers);
		if (helper != null) {
			jnpc.lookAt(EntityAnchorArgument.Anchor.EYES, helper.getEyePosition());
		}
		if (this.ticks < this.celebrateTicks) {
			this.moves.tick(jnpc, jnpc.serverLevel(), this.ticks);
		} else {
			this.moves.release(jnpc); // a espera: parado, de pé, olhando para o ajudante
		}
		if (!this.thanked && this.ticks >= this.celebrateTicks - CelebrationMoves.SPEECH_TICKS_BEFORE_END) {
			jnpc.swing(InteractionHand.MAIN_HAND, true);
			this.thank(jnpc);
		}
		if (this.ticks >= this.totalTicks) {
			this.finish(jnpc);
			return false;
		}
		return true;
	}

	/**
	 * Uma luta, poção ou fuga assumiu o tick: solta as "teclas" de pular e agachar e, se a interrupção já durou
	 * demais, acaba. Chamado pelo JnpcBrain.tick a cada tick interrompido.
	 *
	 * @param jnpc     o JNPC
	 * @param starting {@code true} no primeiro tick da interrupção (depois, quem mexe nas teclas é o combate)
	 * @return {@code true} se a comemoração continua depois; {@code false} se acabou
	 */
	boolean interrupted(JnpcPlayer jnpc, boolean starting) {
		if (starting) {
			this.moves.release(jnpc);
		}
		if (this.isOverdue(jnpc)) {
			this.thank(jnpc);
			return false;
		}
		return true;
	}

	/**
	 * Diz se já passou do tempo dela com as interrupções.
	 *
	 * @param jnpc o JNPC (dá o relógio do mundo)
	 * @return {@code true} se precisa acabar já
	 */
	private boolean isOverdue(JnpcPlayer jnpc) {
		return jnpc.level().getGameTime() - this.startGameTime > this.totalTicks + MAX_INTERRUPTION_TICKS;
	}

	/**
	 * O agradecimento, uma vez só.
	 *
	 * @param jnpc o JNPC
	 */
	private void thank(JnpcPlayer jnpc) {
		if (!this.thanked) {
			this.thanked = true;
			SosEvents.thank(jnpc, this.helpers);
		}
	}

	/**
	 * O fim: solta as teclas, agradece se ainda não agradeceu e anota no log.
	 *
	 * @param jnpc o JNPC
	 */
	private void finish(JnpcPlayer jnpc) {
		this.moves.release(jnpc);
		this.thank(jnpc);
		ImStillHere.LOGGER.info("JNPC of {} finished celebrating its rescue (horn={} rockets={} ticks={})", jnpc.getScoreboardName(),
				this.moves.usedHorn(), this.moves.rocketsFired(), this.ticks);
	}
}
