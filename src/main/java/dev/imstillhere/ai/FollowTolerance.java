/*
 * FollowTolerance.java: o que o JNPC que está SEGUINDO alguém faz quando um jogador bate nele.
 *
 * Decisões do usuário (2026-12-29). No meio de uma luta é fácil acertar o JNPC sem querer, e ele não deve
 * fugir de quem segue nem brigar com os companheiros dessa pessoa:
 *  - VIDA CRÍTICA (follow.critical_hearts): afasta-se de QUALQUER agressor, sem revidar. Vem antes de tudo:
 *    sem isso, perdoar sempre deixaria alguém matá-lo sem reação;
 *  - QUEM ELE SEGUE: sempre perdoa;
 *  - COMPANHEIRO (mesmo time do jogo ou do FTB Teams, ou tempo próximo: CompanionBonds): perdoa até
 *    follow.companion_forgive_hits golpes em follow.companion_forgive_seconds. No seguinte, quebra o laço e
 *    fica atrás de quem segue, sem revidar. O time não se quebra;
 *  - ESTRANHO: no 1º golpe avisa com uma fala e fica atrás de quem segue; no 2º, em até
 *    follow.stranger_warn_seconds, vale a regra comum (PlayerThreat: luta ou foge pela chance).
 *
 * Fora do "seguir" nada disto roda: a regra comum vale desde o primeiro golpe.
 *
 * MEMÓRIA: os golpes contados ficam só na memória. Um reinício do servidor zera a conta, o que é aceitável
 * porque ela dura segundos. O laço, que demora a se formar, é gravado (CompanionBonds).
 *
 * CONEXÕES: um objeto por JNPC, criado pelo JnpcBrain; perguntado pelo PlayerThreat a cada golpe de jogador.
 */
package dev.imstillhere.ai;

import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.CompanionBonds;
import dev.imstillhere.jnpc.FtbTeams;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Team;
import org.jetbrains.annotations.Nullable;

/**
 * Conta os golpes de jogadores durante o "seguir" e escolhe a reação.
 */
public class FollowTolerance {

	/** A reação a um golpe de jogador. */
	public enum Reaction {
		/** Finge que não foi nada: continua seguindo. */
		FORGIVE,
		/** Avisa com uma fala e fica atrás de quem segue. */
		WARN,
		/** Fica atrás de quem segue, sem falar nem revidar. */
		STEP_BACK,
		/** Vida crítica: foge do agressor sem revidar, nem encurralado. */
		FLEE_WITHOUT_FIGHTING,
		/** A regra comum: luta ou foge, pela chance de vencer. */
		COMMON_RULE
	}

	/** Pontos de vida por coração (no jogo, 1 coração = 2 de vida). */
	private static final float HEALTH_PER_HEART = 2.0F;

	/** Golpes recentes de cada companheiro (tick do jogo de cada golpe, do mais velho ao mais novo). */
	private final Map<UUID, Deque<Long>> companionHits = new HashMap<>();

	/** Estranhos avisados: até que tick do jogo um novo golpe já vale como ataque. */
	private final Map<UUID, Long> warnedUntil = new HashMap<>();

	/**
	 * Escolhe a reação a um golpe que acabou de acontecer (e conta esse golpe).
	 *
	 * @param jnpc     o JNPC que apanhou
	 * @param attacker o jogador que bateu
	 * @param followed quem o JNPC está seguindo
	 * @return a reação
	 */
	public Reaction onHit(JnpcPlayer jnpc, Player attacker, ServerPlayer followed) {
		if (jnpc.getHealth() <= ImStillHereConfig.FOLLOW_CRITICAL_HEARTS.get() * HEALTH_PER_HEART) {
			return Reaction.FLEE_WITHOUT_FIGHTING;
		}
		if (attacker == followed) {
			return Reaction.FORGIVE;
		}
		long now = jnpc.level().getGameTime();
		UUID id = attacker.getUUID();
		CompanionBonds bonds = CompanionBonds.get(followed.server);
		if (isTeammate(jnpc, attacker, followed)
				|| ImStillHereConfig.FOLLOW_COMPANION_BY_TIME.get() && bonds.areCompanions(id, followed.getUUID())) {
			Deque<Long> hits = this.companionHits.computeIfAbsent(id, key -> new ArrayDeque<>());
			long window = ImStillHereConfig.ticks(ImStillHereConfig.FOLLOW_COMPANION_FORGIVE_SECONDS);
			while (!hits.isEmpty() && now - hits.peekFirst() > window) {
				hits.removeFirst(); // golpe velho demais: não conta mais
			}
			hits.addLast(now);
			if (hits.size() <= ImStillHereConfig.FOLLOW_COMPANION_FORGIVE_HITS.get()) {
				return Reaction.FORGIVE;
			}
			// Quem só era companheiro pelo tempo volta a ser estranho; quem é do time continua companheiro.
			bonds.breakBond(id, followed.getUUID());
			return Reaction.STEP_BACK;
		}
		boolean alreadyWarned = now <= this.warnedUntil.getOrDefault(id, Long.MIN_VALUE);
		if (alreadyWarned) {
			// Briga de verdade: enquanto durar o medo (combat.player_flee_seconds), nenhum golpe novo volta a ser
			// tratado como "o primeiro".
			this.warnedUntil.put(id, now + ImStillHereConfig.ticks(ImStillHereConfig.COMBAT_PLAYER_FLEE_SECONDS));
			return Reaction.COMMON_RULE;
		}
		this.warnedUntil.put(id, now + ImStillHereConfig.ticks(ImStillHereConfig.FOLLOW_STRANGER_WARN_SECONDS));
		return Reaction.WARN;
	}

	/**
	 * Diz se um jogador é amigo: a pessoa seguida, alguém do time ou com laço de amizade com o dono do JNPC ou
	 * com quem ele segue. O modo agressivo nunca ataca um amigo.
	 *
	 * @param jnpc     o JNPC
	 * @param player   o jogador
	 * @param followed quem o JNPC segue, ou {@code null} na patrulha
	 * @return {@code true} se é amigo
	 */
	public static boolean isFriend(JnpcPlayer jnpc, Player player, @Nullable ServerPlayer followed) {
		if (player == followed || isTeammate(jnpc, player, followed)) {
			return true;
		}
		if (!ImStillHereConfig.FOLLOW_COMPANION_BY_TIME.get()) {
			return false;
		}
		CompanionBonds bonds = CompanionBonds.get(jnpc.server);
		return bonds.areCompanions(player.getUUID(), jnpc.getUUID())
				|| followed != null && bonds.areCompanions(player.getUUID(), followed.getUUID());
	}

	/**
	 * Diz se o agressor é do mesmo time de quem o JNPC segue ou do dono do JNPC (que tem o mesmo nome e o
	 * mesmo UUID do JNPC, então o time dele é o do próprio JNPC).
	 *
	 * @param jnpc     o JNPC
	 * @param attacker quem bateu
	 * @param followed quem o JNPC segue, ou {@code null} se não segue ninguém
	 * @return {@code true} se é do time
	 */
	private static boolean isTeammate(JnpcPlayer jnpc, Player attacker, @Nullable ServerPlayer followed) {
		if (!ImStillHereConfig.FOLLOW_COMPANION_BY_TEAM.get()) {
			return false;
		}
		Team team = attacker.getTeam(); // time do próprio jogo (comando /team)
		if (team != null && (team == jnpc.getTeam() || followed != null && team == followed.getTeam())) {
			return true;
		}
		return FtbTeams.sameTeam(attacker.getUUID(), jnpc.getUUID())
				|| followed != null && FtbTeams.sameTeam(attacker.getUUID(), followed.getUUID());
	}
}
