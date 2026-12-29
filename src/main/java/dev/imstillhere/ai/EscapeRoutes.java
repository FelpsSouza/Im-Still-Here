/*
 * EscapeRoutes.java: escolhe por onde o JNPC foge, comparando várias saídas.
 *
 * POR QUE EXISTE (pedido do usuário, 2026-12-29): o JNPC fugia só em linha reta (ou para a base) e, ao passar
 * ao lado de uma beira alta ou com o perigo colado nele, já se considerava encurralado e parava para lutar,
 * mesmo com saída livre por outro lado. Agora ele só se considera encurralado quando não acha saída, ou
 * quando tentou outras direções e o perigo continuou colado. Vale para todo perigo do qual ele foge
 * (jogadores, pillagers e os outros da tag jnpc_flee_from, e monstros na patrulha pacífica).
 *
 * O QUE É UMA SAÍDA: um caminho a pé que termina mais longe do perigo do que o JNPC está agora e que não passa
 * por cima dele no meio.
 *
 * CONEXÕES: criado e usado pelo RaiderAvoidance (flee); usa o JnpcNavigator.findPath para calcular.
 */
package dev.imstillhere.ai;

import dev.imstillhere.jnpc.JnpcPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Procura de saídas para a fuga. Guarda a última direção escolhida, para o JNPC não ficar indo e voltando
 * entre duas saídas parecidas.
 */
final class EscapeRoutes {

	/** Quantas direções testar em volta do JNPC (8 = de 45 em 45 graus, como uma rosa dos ventos). */
	private static final int DIRECTIONS = 8;

	/** Nenhuma direção escolhida ainda. */
	private static final int NO_DIRECTION = -1;

	/** Quantos blocos mais longe do perigo o fim do caminho precisa ficar para valer a pena. */
	private static final double MIN_GAIN = 3.0;

	/**
	 * Quanto da distância atual o caminho precisa manter do perigo em todos os pontos (0,75 = 75%). Evita
	 * caminhos que passam por cima dele.
	 */
	private static final double MIN_KEPT_DISTANCE = 0.75;

	/** Pontos a mais (em blocos) para continuar na direção já escolhida: evita o vai e vem. */
	private static final double SAME_DIRECTION_BONUS = 6.0;

	/**
	 * Pontos a menos (em blocos) para a linha reta para longe do perigo, quando ela já foi tentada e não
	 * bastou. Não é proibida: pode ser a única saída.
	 */
	private static final double STRAIGHT_PENALTY = 8.0;

	/** Folga (blocos) em volta do destino para o caminho contar como chegado. */
	private static final int ACCURACY = 2;

	/** O JNPC. */
	private final JnpcPlayer jnpc;

	/** A última direção escolhida (0 a DIRECTIONS - 1), ou NO_DIRECTION. */
	private int lastDirection = NO_DIRECTION;

	/**
	 * Cria a procura de saídas de um JNPC.
	 *
	 * @param jnpc o JNPC
	 */
	EscapeRoutes(JnpcPlayer jnpc) {
		this.jnpc = jnpc;
	}

	/** Esquece a direção escolhida. Chamado no começo de cada fuga e ao começar a tentar outras direções. */
	void reset() {
		this.lastDirection = NO_DIRECTION;
	}

	/**
	 * Escolhe a saída. Primeiro o destino preferido (a base, o alvo seguido ou a linha reta para longe); se ele
	 * não serve, a melhor das direções em volta. O custo (até 9 caminhos) só acontece quando o preferido não
	 * serve, e quem chama faz isso no máximo 2 vezes por segundo.
	 *
	 * @param danger    o perigo
	 * @param preferred o destino preferido
	 * @param distance  a quantos blocos procurar (raids.flee_step)
	 * @param detour    {@code true} se o caminho preferido já foi tentado e o perigo continuou colado
	 * @return o caminho, ou {@code null} se não há saída
	 */
	@Nullable Path choose(LivingEntity danger, Vec3 preferred, double distance, boolean detour) {
		if (!detour) {
			Path path = this.jnpc.navigator().findPath(BlockPos.containing(preferred), ACCURACY);
			if (this.gain(path, danger) >= MIN_GAIN) {
				this.lastDirection = NO_DIRECTION;
				return path;
			}
		}
		// A direção que mais se aproxima da linha reta para longe do perigo.
		double straightAngle = Mth.atan2(this.jnpc.getZ() - danger.getZ(), this.jnpc.getX() - danger.getX());
		int straight = Math.floorMod((int) Math.round(straightAngle / (Math.PI * 2.0) * DIRECTIONS), DIRECTIONS);
		Path best = null;
		double bestScore = 0.0;
		int bestDirection = NO_DIRECTION;
		for (int direction = 0; direction < DIRECTIONS; direction++) {
			double angle = Math.PI * 2.0 * direction / DIRECTIONS;
			BlockPos target = BlockPos.containing(this.jnpc.position().add(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance));
			Path path = this.jnpc.navigator().findPath(target, ACCURACY);
			double score = this.gain(path, danger);
			if (score < MIN_GAIN) {
				continue;
			}
			if (direction == this.lastDirection) {
				score += SAME_DIRECTION_BONUS;
			} else if (detour && direction == straight) {
				score -= STRAIGHT_PENALTY;
			}
			if (best == null || score > bestScore) {
				best = path;
				bestScore = score;
				bestDirection = direction;
			}
		}
		this.lastDirection = bestDirection;
		return best;
	}

	/**
	 * Quantos blocos mais longe do perigo o JNPC fica no fim do caminho.
	 *
	 * @param path   o caminho, ou {@code null}
	 * @param danger o perigo
	 * @return o ganho; negativo infinito se não há caminho ou se ele passa perto demais do perigo
	 */
	private double gain(@Nullable Path path, LivingEntity danger) {
		if (path == null || path.getNodeCount() == 0) {
			return Double.NEGATIVE_INFINITY;
		}
		double now = this.jnpc.distanceTo(danger);
		double end = now;
		for (int i = 0; i < path.getNodeCount(); i++) {
			end = Vec3.atBottomCenterOf(path.getNodePos(i)).distanceTo(danger.position());
			// O nó 0 é onde o JNPC já está (arredondado para o centro do bloco): não é uma escolha.
			if (i > 0 && end < now * MIN_KEPT_DISTANCE) {
				return Double.NEGATIVE_INFINITY;
			}
		}
		return end - now;
	}
}
