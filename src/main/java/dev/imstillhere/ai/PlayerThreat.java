/*
 * PlayerThreat.java — o que o JNPC faz quando um JOGADOR o ataca (Fase 5, pedido do usuário em 2026-12-08).
 *
 * PAPEL NO MOD: antes, jogadores ficavam fora da autodefesa: o JNPC apanhava e seguia a tarefa. Agora,
 * a cada golpe de um jogador, o JNPC faz a conta da chance de vencer (FarCombat.winChanceAgainstPlayer,
 * a arma e a armadura reais dos dois) e escolhe o que preserva a própria vida:
 *   - chance igual ou acima de combat.player_min_win_chance: luta contra o jogador (JnpcCombat);
 *   - abaixo: foge dele (RaiderAvoidance), por combat.player_flee_seconds depois do último golpe.
 * Encurralado na fuga, ele se defende mesmo assim (a regra de sempre da fuga).
 *
 * SEGUINDO ALGUÉM (decisão do usuário, 2026-12-29), a conta acima espera: o FollowTolerance decide antes se o
 * golpe é perdoado (de quem ele segue ou de um companheiro), se vira um aviso ou se é um ataque de verdade.
 *
 * CONEXÕES: chamado por JnpcBrain.onHurtBy (que recebe o golpe de CombatEvents). Usa
 * FarCombat.winChanceAgainstPlayer para a conta, JnpcCombat.defendAgainstPlayer para lutar e
 * RaiderAvoidance.fleeFromPlayer para fugir.
 *
 * ARMADILHA: com a gamerule pvp desligada o golpe de um jogador nem chega aqui (o jogo o anula antes),
 * e o JNPC também não conseguiria bater no jogador. Com pvp ligado, os dois lados valem.
 */
package dev.imstillhere.ai;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.jnpc.FarCombat;
import dev.imstillhere.jnpc.JnpcMessages;
import dev.imstillhere.jnpc.JnpcPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Decide, a cada golpe de um jogador, se o JNPC luta ou foge. Só métodos estáticos: o estado da luta
 * fica no {@link JnpcCombat} e o da fuga no {@link RaiderAvoidance}.
 */
public final class PlayerThreat {

	/** Só métodos estáticos: ninguém cria um PlayerThreat. */
	private PlayerThreat() {
	}

	/**
	 * Um jogador acabou de machucar o JNPC: faz a conta e escolhe lutar ou fugir. Escreve a escolha no
	 * log (com a chance), para os testes.
	 *
	 * @param brain    o cérebro do JNPC
	 * @param attacker o jogador
	 */
	public static void onHurtByPlayer(JnpcBrain brain, Player attacker) {
		JnpcPlayer jnpc = brain.jnpc();
		if (attacker == jnpc || attacker instanceof JnpcPlayer || attacker.isSpectator() || !attacker.isAlive()) {
			return; // outro JNPC (golpe perdido) ou alguém que não está no jogo de verdade
		}
		// Seguindo alguém: um golpe pode ser acidente. Só um ataque de verdade continua para a regra comum.
		// Já lutando com ele (modo agressivo, ou uma briga em andamento) não há o que perdoar.
		if (brain.combat().target() != attacker && brain.behavior() instanceof FollowBehavior follow && follow.target(brain) instanceof ServerPlayer followed
				&& handledWhileFollowing(brain, follow, attacker, followed)) {
			return;
		}
		// Fase 6, evento 10: quem ataca o JNPC não é mais cumprimentado por ele nesta sessão.
		dev.imstillhere.event.Greeting.markHostile(jnpc, attacker.getUUID());
		double chance = FarCombat.winChanceAgainstPlayer(jnpc, attacker);
		double minimum = ImStillHereConfig.COMBAT_PLAYER_MIN_WIN_CHANCE.get();
		if (chance >= minimum) {
			ImStillHere.LOGGER.info("JNPC of {} was attacked by player {} and will fight back ({}% chance)",
					jnpc.getScoreboardName(), attacker.getScoreboardName(), Math.round(chance * 100.0));
			brain.combat().defendAgainstPlayer(attacker);
		} else {
			ImStillHere.LOGGER.info("JNPC of {} was attacked by player {} and will flee ({}% chance)",
					jnpc.getScoreboardName(), attacker.getScoreboardName(), Math.round(chance * 100.0));
			brain.combat().dropPlayer(attacker); // estava lutando com ele e a chance caiu: larga a luta
			brain.raiders().fleeFromPlayer(attacker, true);
		}
	}

	/**
	 * Golpe de um jogador com o JNPC seguindo alguém: pergunta a reação ao {@link FollowTolerance} e a executa.
	 *
	 * @param brain    o cérebro do JNPC
	 * @param follow   o "seguir" em andamento
	 * @param attacker quem bateu
	 * @param followed quem o JNPC segue
	 * @return {@code true} se o golpe já foi resolvido aqui; {@code false} para a regra comum (lutar ou fugir)
	 */
	private static boolean handledWhileFollowing(JnpcBrain brain, FollowBehavior follow, Player attacker, ServerPlayer followed) {
		JnpcPlayer jnpc = brain.jnpc();
		FollowTolerance.Reaction reaction = brain.followTolerance().onHit(jnpc, attacker, followed);
		ImStillHere.LOGGER.info("JNPC of {} was hit by player {} while following {}: {}", jnpc.getScoreboardName(),
				attacker.getScoreboardName(), followed.getScoreboardName(), reaction);
		switch (reaction) {
			case FORGIVE -> {
			}
			case WARN -> {
				String warning = JnpcMessages.pick(JnpcMessages.FOLLOW_WARNING, jnpc.getRandom(), jnpc.getScoreboardName());
				if (warning != null && attacker instanceof ServerPlayer listener) {
					brain.sayTo(listener, warning);
				}
				follow.stepBackFrom(attacker);
			}
			case STEP_BACK -> {
				// Passou do limite: o JNPC também deixa de cumprimentá-lo (Fase 6, evento 10).
				dev.imstillhere.event.Greeting.markHostile(jnpc, attacker.getUUID());
				follow.stepBackFrom(attacker);
			}
			case FLEE_WITHOUT_FIGHTING -> {
				brain.combat().dropPlayer(attacker);
				brain.raiders().fleeFromPlayer(attacker, false);
			}
			case COMMON_RULE -> {
				return false;
			}
		}
		return true;
	}
}
