/*
 * CelebrationMoves.java: os gestos que as comemorações do JNPC têm em comum (Fase 6, eventos 1 e 9).
 *
 * O QUE FAZ: conta, tick a tick, os saltos agachando no ar, o toque do chifre e a sequência de foguetes. Quem
 * usa decide o resto (para quem olhar, a fala, os aldeões, quando acaba).
 *
 * POR QUE UM ARQUIVO SÓ PARA ISSO: o Retorno triunfal (CelebrateBehavior) e a comemoração do Pedido de Socorro
 * (SosCelebration) fazem os mesmos gestos; com o código num lugar só, uma mudança (ex.: o intervalo entre os
 * foguetes) vale para os dois.
 *
 * CONEXÕES: usado pelo CelebrateBehavior e pelo SosCelebration; usa o EventSignals (chifre e foguete).
 */
package dev.imstillhere.ai;

import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.event.EventSignals;
import dev.imstillhere.jnpc.JnpcPlayer;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.ItemStack;

/**
 * Saltos, chifre e foguetes de uma comemoração. Um objeto por comemoração.
 */
final class CelebrationMoves {

	/** Quantos saltos o JNPC dá (pedido do usuário: "saltos e o ato de agachar durante os saltos"). */
	private static final int JUMPS = 3;

	/** Tick (da comemoração) do primeiro salto: um instante parado, olhando para o jogador, antes de pular. */
	static final int FIRST_JUMP_TICK = 5;

	/** Ticks antes do fim em que o JNPC balança o braço e diz a fala (10 = 0,5 s). */
	static final int SPEECH_TICKS_BEFORE_END = 10;

	/** Altura (blocos) acima dos pés de onde sai o som do chifre e o foguete do JNPC. */
	private static final double SIGNAL_HEIGHT = 1.5;

	/** Altura (blocos) acima do lugar em que o som distante do foguete parece explodir. */
	private static final double FAR_BLAST_HEIGHT = 20.0;

	/** Ticks do jogo em 1 segundo. */
	private static final double TICKS_PER_SECOND = 20.0;

	/** Quantos ticks dura a comemoração (os saltos são espalhados por ela). */
	private final int totalTicks;

	/** Quantos foguetes, no máximo, o JNPC solta. */
	private final int maxRockets;

	/** Para que os foguetes são gastos (vai para o log). */
	private final String reason;

	/** Ticks entre um foguete e o seguinte (events.rocket_interval_seconds). */
	private final int rocketInterval;

	/** Saltos já dados. */
	private int jumpsDone;

	/** O chifre já tocou (ou não havia chifre). */
	private boolean hornDone;

	/** O chifre tocou de fato (para o registro). */
	private boolean usedHorn;

	/** Foguetes já soltos. */
	private int rocketsFired;

	/** Os foguetes acabaram antes do máximo. */
	private boolean rocketsGone;

	/**
	 * Prepara os gestos.
	 *
	 * @param totalTicks quantos ticks dura a comemoração
	 * @param maxRockets quantos foguetes, no máximo (ele solta menos se tiver menos)
	 * @param reason     para que os foguetes são gastos (texto do log, em inglês)
	 */
	CelebrationMoves(int totalTicks, int maxRockets, String reason) {
		this.totalTicks = totalTicks;
		this.maxRockets = maxRockets;
		this.reason = reason;
		// O jogo anda em ticks de 0,05 s: 0,25 s = 5 ticks. No mínimo 1, para nunca dividir por zero.
		this.rocketInterval = Math.max(1, (int) Math.round(ImStillHereConfig.EVENTS_ROCKET_INTERVAL_SECONDS.get() * TICKS_PER_SECOND));
	}

	/**
	 * Um tick dos gestos.
	 *
	 * @param jnpc  o JNPC
	 * @param level a dimensão dele
	 * @param ticks ticks desde o começo da comemoração (o primeiro é 1)
	 */
	void tick(JnpcPlayer jnpc, ServerLevel level, int ticks) {
		this.tickJumps(jnpc, ticks);
		if (ticks >= FIRST_JUMP_TICK) {
			this.tickSignals(jnpc, level, ticks);
		}
	}

	/**
	 * Os saltos: pula quando está no chão e é a hora do próximo salto; agacha enquanto está no ar e levanta ao
	 * tocar o chão. O pulo é a "tecla" de pular (setJumping): a física do jogador (aiStep) pula sozinha quando
	 * a tecla está apertada e ele está no chão.
	 *
	 * @param jnpc  o JNPC
	 * @param ticks ticks desde o começo
	 */
	private void tickJumps(JnpcPlayer jnpc, int ticks) {
		// Os saltos ficam espalhados pela comemoração, deixando o fim livre para a fala.
		int spacing = Math.max(1, (this.totalTicks - SPEECH_TICKS_BEFORE_END - FIRST_JUMP_TICK) / JUMPS);
		boolean jumpTime = this.jumpsDone < JUMPS && ticks >= FIRST_JUMP_TICK + this.jumpsDone * spacing;
		if (jumpTime && jnpc.onGround()) {
			jnpc.setJumping(true);
			this.jumpsDone++;
		} else {
			jnpc.setJumping(false);
		}
		// Agachado só no ar (o "pulinho agachado" de um jogador feliz).
		jnpc.setShiftKeyDown(!jnpc.onGround() && this.jumpsDone > 0);
	}

	/**
	 * O chifre (uma vez, no primeiro salto; não se gasta) e os foguetes do JNPC, um a cada intervalo, até o
	 * máximo ou acabarem (os foguetes se gastam).
	 *
	 * @param jnpc  o JNPC
	 * @param level a dimensão
	 * @param ticks ticks desde o começo
	 */
	private void tickSignals(JnpcPlayer jnpc, ServerLevel level, int ticks) {
		if (!this.hornDone) {
			this.hornDone = true;
			Holder<Instrument> horn = EventSignals.hornOf(jnpc);
			if (horn != null) {
				EventSignals.playHorn(level, jnpc, jnpc.position().add(0.0, SIGNAL_HEIGHT, 0.0), horn.value());
				this.usedHorn = true;
			}
		}
		if (this.rocketsGone || this.rocketsFired >= this.maxRockets || (ticks - FIRST_JUMP_TICK) % this.rocketInterval != 0) {
			return;
		}
		ItemStack rocket = EventSignals.takeRocket(jnpc, this.reason);
		if (rocket == null) {
			this.rocketsGone = true; // acabaram: sem foguetes, só o chifre
			return;
		}
		EventSignals.fireRocket(level, jnpc.position().add(0.0, SIGNAL_HEIGHT, 0.0), rocket, FAR_BLAST_HEIGHT);
		this.rocketsFired++;
	}

	/**
	 * Solta as "teclas" de pular e agachar. Chamado no fim da comemoração e quando uma luta a interrompe:
	 * sem isso o JNPC continuaria pulando ou agachado.
	 *
	 * @param jnpc o JNPC
	 */
	void release(JnpcPlayer jnpc) {
		jnpc.setShiftKeyDown(false);
		jnpc.setJumping(false);
	}

	/**
	 * Diz se o chifre tocou.
	 *
	 * @return {@code true} se havia chifre e ele tocou
	 */
	boolean usedHorn() {
		return this.usedHorn;
	}

	/**
	 * Quantos foguetes o JNPC soltou (e gastou).
	 *
	 * @return a quantidade
	 */
	int rocketsFired() {
		return this.rocketsFired;
	}
}
