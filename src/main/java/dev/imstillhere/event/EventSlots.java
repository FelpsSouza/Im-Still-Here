/*
 * EventSlots.java: as vagas do teto de eventos (events.max_per_session) dentro de UMA conta longe
 * (Fase 6, fechamento).
 *
 * POR QUE EXISTE: o acampamento (evento 4) e a Ajuda do golem (evento 8) acontecem DENTRO da conta longe
 * (FarClock.simulate), mas só são contados no teto quando a conta é aplicada, na volta (onApplied de cada
 * um). Antes, os dois pediam a permissão na saída para longe (EventRules.canStart) e cada um via o teto como
 * estava naquela hora: com 2 de 3 eventos usados, os dois eram liberados e a sessão chegava a 4 de 3 (achado
 * no teste do fechamento, 2026-12-12).
 *
 * COMO FUNCIONA: a conta começa com as vagas que sobram no teto (EventRules.slotsForSimulation). O primeiro
 * dos dois eventos a acontecer no tempo da conta pega uma vaga (take); sem vaga, ele não acontece. Uma ajuda
 * do golem desfeita (o JNPC morreu naquela luta) devolve a vaga (giveBack). O que a previsão da saída
 * calculou fica gravado como "reserva" (CampGate.windowEnd, GolemGate.predicted): a tempestade e o Pedido de
 * Socorro, que podem começar com o JNPC longe, contam as reservas (EventRules.reservedSlots).
 *
 * Os eventos forçados pelo comando de teste não usam vagas (eles já ficam fora do teto).
 *
 * CONEXÕES: criado pelo FarClock.simulate e passado aos planejadores do CampEvent e do GolemHelpEvent.
 */
package dev.imstillhere.event;

/**
 * Contador de vagas do teto de eventos numa conta longe. Mutável e de vida curta: existe só durante uma
 * chamada do FarClock.simulate (não é gravado).
 */
public final class EventSlots {

	/** Quantas vagas ainda sobram nesta conta. */
	private int left;

	/**
	 * @param left as vagas que sobram no teto no começo da conta (menor que 0 vira 0)
	 */
	public EventSlots(int left) {
		this.left = Math.max(0, left);
	}

	/**
	 * Tenta pegar uma vaga para um evento que vai acontecer agora na conta.
	 *
	 * @return {@code true} se havia vaga (ela foi pega); {@code false} se o teto já está cheio
	 */
	public boolean take() {
		if (this.left <= 0) {
			return false;
		}
		this.left--;
		return true;
	}

	/**
	 * Devolve uma vaga pega por um evento que foi desfeito na própria conta (a Ajuda do golem na luta em que o
	 * JNPC morreu não conta, por decisão do usuário).
	 */
	public void giveBack() {
		this.left++;
	}
}
