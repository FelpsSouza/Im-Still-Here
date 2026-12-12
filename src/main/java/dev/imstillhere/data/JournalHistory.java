/*
 * JournalHistory.java: as últimas sessões do JNPC já encerradas, que o Diário de Expedição conta (Fase 6,
 * evento 2).
 *
 * FORMA C (decisão do usuário em 2026-12-10): um livro só, que acumula as últimas sessões, a mais nova
 * primeiro. O livro não é guardado pronto: a cada login ele é refeito a partir desta lista. Quantas
 * sessões ficam: events.journal_sessions (padrão 5).
 *
 * EDIÇÃO: cada sessão encerrada (com pelo menos events.journal_min_minutes) aumenta o número da edição.
 * O livro mostra "Edição nº N", e o mod troca no inventário só o Diário de edição mais alta (as edições
 * antigas ficam como lembrança). Ver a montagem do livro (etapa 6).
 *
 * ONDE FICA: attachment JOURNAL_HISTORY (ModAttachments), no .dat do jogador, com copyOnDeath (morrer não
 * apaga a história).
 *
 * CONEXÕES: atualizado pelo JournalRecorder.finish; lido pela montagem do livro.
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * O histórico do Diário. Um record (não muda depois de criado): "mudar" é criar uma cópia. As sessões
 * dentro dele já estão encerradas e não recebem mais somas.
 *
 * @param edition  o número da última edição (quantas sessões já foram para o Diário); 0 = nenhuma
 * @param sessions as últimas sessões, da mais nova para a mais antiga
 */
public record JournalHistory(int edition, List<JournalSession> sessions) {

	/** Histórico vazio (o valor padrão do attachment). Seguro como constante: o record não muda. */
	public static final JournalHistory EMPTY = new JournalHistory(0, List.of());

	/** Codec: como o histórico é gravado no NBT. */
	public static final Codec<JournalHistory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.optionalFieldOf("edition", 0).forGetter(JournalHistory::edition),
			JournalSession.CODEC.listOf().optionalFieldOf("sessions", List.of()).forGetter(JournalHistory::sessions)
	).apply(instance, JournalHistory::new));

	/** @return {@code true} se nenhuma sessão foi registrada ainda */
	public boolean isEmpty() {
		return this.edition == 0 && this.sessions.isEmpty();
	}

	/**
	 * Cópia com uma sessão nova na frente e a edição seguinte. As mais antigas saem se passarem do limite.
	 *
	 * @param session     a sessão encerrada
	 * @param maxSessions quantas sessões guardar (events.journal_sessions)
	 * @return o histórico novo
	 */
	public JournalHistory withSession(JournalSession session, int maxSessions) {
		List<JournalSession> list = new ArrayList<>(this.sessions.size() + 1);
		list.add(session);
		list.addAll(this.sessions);
		while (list.size() > Math.max(1, maxSessions)) {
			list.removeLast();
		}
		return new JournalHistory(this.edition + 1, List.copyOf(list));
	}
}
