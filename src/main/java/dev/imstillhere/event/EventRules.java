/*
 * EventRules.java: as regras comuns a todos os eventos da Fase 6.
 *
 * REGRAS (PROXIMOS_PASSOS.md, Fase 6, "Regras comuns a todos os eventos"):
 *  - raridade: no máximo events.max_per_session eventos por sessão do JNPC, além do cooldown de cada
 *    evento (canStart);
 *  - cada evento deixa um registro do que aconteceu para o Diário de Expedição (addRecord).
 *
 * A SESSÃO: a ficha do JNPC (JnpcRecord) é criada a cada logout; o createdAtMillis dela é o número da
 * sessão. A ficha de eventos (JnpcEventState) guarda de que sessão são os contadores: se não bate, a
 * parte da sessão é zerada (os cooldowns ficam). Assim não é preciso "zerar" nada no login.
 *
 * O RELÓGIO: os cooldowns usam o relógio do mundo (getGameTime da Overworld), que só anda com o servidor
 * ligado, como o resto do mod (decisão do usuário: "horas de jogo" = tempo de servidor ligado).
 *
 * CONEXÕES: os dados ficam no EventSavedData (events.dat). Usada pelos eventos (ex.: SosEvents) e pelo
 * FarCombat (bônus de menos dano nas lutas longe).
 */
package dev.imstillhere.event;

import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.EventRecord;
import dev.imstillhere.data.EventSavedData;
import dev.imstillhere.data.JnpcEventState;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.JnpcSavedData;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * Regras comuns dos eventos. Só métodos estáticos.
 */
public final class EventRules {

	/** Ticks de jogo por hora (20 por segundo x 3600). */
	public static final long TICKS_PER_HOUR = 20L * 3600L;

	/** Ticks de jogo por minuto (20 por segundo x 60). */
	public static final long TICKS_PER_MINUTE = 20L * 60L;

	/** Só métodos estáticos: ninguém cria um EventRules. */
	private EventRules() {
	}

	/**
	 * A ficha de eventos do JNPC na sessão atual: se a gravada é de outra sessão, devolve a de uma sessão
	 * nova (contadores, bônus e registros zerados; cooldowns mantidos). Não grava nada.
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC (dá o número da sessão)
	 * @return a ficha de eventos da sessão atual
	 */
	public static JnpcEventState state(MinecraftServer server, JnpcRecord record) {
		return state(server, record.uuid(), record.createdAtMillis());
	}

	/**
	 * Igual a {@link #state(MinecraftServer, JnpcRecord)}, com o UUID e o número da sessão soltos (usado
	 * quando a ficha do JNPC já não existe, ex.: no login do jogador, depois de o JNPC sair do mundo).
	 *
	 * @param server  o servidor
	 * @param uuid    o UUID do jogador do JNPC
	 * @param session o número da sessão (createdAtMillis da ficha)
	 * @return a ficha de eventos da sessão
	 */
	public static JnpcEventState state(MinecraftServer server, UUID uuid, long session) {
		JnpcEventState stored = EventSavedData.get(server).jnpc(uuid);
		return stored.session() == session ? stored : stored.newSession(session);
	}

	/**
	 * Diz se um evento pode começar agora para este JNPC, pelas regras comuns: o evento está ligado, o
	 * teto da sessão não foi atingido, o evento não passou do limite dele na sessão e o cooldown acabou.
	 * As condições próprias do evento (lugar, hora, tarefa...) ficam com quem chama.
	 *
	 * @param server         o servidor
	 * @param record         a ficha do JNPC
	 * @param event          o id do evento (ex.: "sos")
	 * @param enabled        a chave events.&lt;evento&gt;_enabled
	 * @param maxThisSession quantas vezes este evento pode acontecer numa sessão (o Pedido de Socorro: 1)
	 * @param now            o relógio do mundo agora (Overworld)
	 * @return {@code true} se pode começar
	 */
	public static boolean canStart(MinecraftServer server, JnpcRecord record, String event, boolean enabled, int maxThisSession, long now) {
		if (!enabled) {
			return false;
		}
		JnpcEventState state = state(server, record);
		// O teto conta também as vagas já reservadas pela previsão da sessão longe atual (acampamento e Ajuda
		// do golem, que só são contados na volta). Sem isso, uma tempestade ou um Pedido de Socorro no meio da
		// sessão longe passava o teto (ver EventSlots).
		return state.eventsThisSession() + reservedSlots(server, record) < ImStillHereConfig.EVENTS_MAX_PER_SESSION.get()
				&& state.countThisSession(event) < maxThisSession
				&& now >= state.readyAt(event);
	}

	/**
	 * Quantas vagas do teto a previsão da sessão longe atual já reservou: o acampamento previsto (janela
	 * gravada no CampGate) e a Ajuda do golem prevista (GolemGate.predicted). Só contam as permissões desta
	 * sessão longe (mesmo farSince da ficha) e as que não foram forçadas pelo comando de teste (essas ficam
	 * fora do teto). Com o JNPC no mundo, as permissões da última sessão longe já foram apagadas na volta (ou
	 * são de outro farSince): o resultado é 0.
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC (dá o farSince)
	 * @return 0, 1 ou 2
	 */
	public static int reservedSlots(MinecraftServer server, JnpcRecord record) {
		EventSavedData data = EventSavedData.get(server);
		int reserved = 0;
		if (data.camp(record.uuid()).filter(gate -> gate.farSince() == record.farSince() && !gate.forced() && gate.windowEnd() > 0L)
				.isPresent()) {
			reserved++;
		}
		if (data.golem(record.uuid()).filter(gate -> gate.farSince() == record.farSince() && !gate.forced() && gate.predicted())
				.isPresent()) {
			reserved++;
		}
		return reserved;
	}

	/**
	 * As vagas do teto que sobram para os eventos de dentro da conta longe (acampamento e Ajuda do golem): o
	 * teto menos os eventos já contados na sessão do JNPC. As reservas NÃO são descontadas: elas são do
	 * próprio cálculo (na volta, a conta de verdade refaz a da previsão e precisa das mesmas vagas).
	 *
	 * @param server o servidor
	 * @param record a ficha do JNPC
	 * @return as vagas (0 ou mais)
	 */
	public static int slotsForSimulation(MinecraftServer server, JnpcRecord record) {
		return Math.max(0, ImStillHereConfig.EVENTS_MAX_PER_SESSION.get() - state(server, record).eventsThisSession());
	}

	/**
	 * Como {@link #canStart}, mas sem o teto da sessão (events.max_per_session): para eventos que ficam fora
	 * dele, como o Retorno triunfal (evento 9, só cosmético). Valem o "ligado", o limite do próprio evento
	 * na sessão e o cooldown.
	 *
	 * @param server         o servidor
	 * @param record         a ficha do JNPC
	 * @param event          o id do evento
	 * @param enabled        a chave events.&lt;evento&gt;_enabled
	 * @param maxThisSession quantas vezes este evento pode acontecer numa sessão
	 * @param now            o relógio do mundo agora (Overworld)
	 * @return {@code true} se pode começar
	 */
	public static boolean canStartOutsideCap(MinecraftServer server, JnpcRecord record, String event, boolean enabled, int maxThisSession,
			long now) {
		if (!enabled) {
			return false;
		}
		JnpcEventState state = state(server, record);
		return state.countThisSession(event) < maxThisSession && now >= state.readyAt(event);
	}

	/**
	 * Como {@link #markStarted}, mas sem ocupar espaço no teto da sessão (ver {@link #canStartOutsideCap}).
	 *
	 * @param server  o servidor
	 * @param record  a ficha do JNPC
	 * @param event   o id do evento
	 * @param readyAt quando ele pode acontecer de novo (relógio do mundo)
	 */
	public static void markStartedOutsideCap(MinecraftServer server, JnpcRecord record, String event, long readyAt) {
		EventSavedData.get(server).putJnpc(record.uuid(), state(server, record).withStarted(event, readyAt, false));
	}

	/**
	 * Marca que um evento começou: conta na sessão (para o teto) e grava o cooldown.
	 *
	 * <p>ORDEM: chame no momento em que o evento nasce (mesmo que depois ele expire sem ninguém chegar),
	 * para o teto e o cooldown valerem desde já e o mesmo evento não nascer duas vezes.
	 *
	 * @param server  o servidor
	 * @param record  a ficha do JNPC
	 * @param event   o id do evento
	 * @param readyAt quando ele pode acontecer de novo (relógio do mundo)
	 */
	public static void markStarted(MinecraftServer server, JnpcRecord record, String event, long readyAt) {
		EventSavedData.get(server).putJnpc(record.uuid(), state(server, record).withStarted(event, readyAt));
	}

	/**
	 * Guarda um registro para o Diário de Expedição (evento 2).
	 *
	 * @param server  o servidor
	 * @param uuid    o UUID do jogador do JNPC
	 * @param session o número da sessão do JNPC (createdAtMillis da ficha; o evento o guarda ao nascer)
	 * @param event   o id do evento
	 * @param outcome como terminou (ex.: "success", "abandoned", "expired")
	 * @param detail  um detalhe livre (pode ser vazio)
	 */
	public static void addRecord(MinecraftServer server, UUID uuid, long session, String event, String outcome, String detail) {
		long now = server.overworld().getGameTime();
		EventSavedData.get(server).putJnpc(uuid, state(server, uuid, session).withRecord(new EventRecord(event, outcome, now, detail)));
	}

	/**
	 * Grava o bônus da sessão: a fração do dano que o JNPC deixa de tomar nas lutas longe.
	 *
	 * @param server    o servidor
	 * @param uuid      o UUID do jogador do JNPC
	 * @param session   o número da sessão do JNPC
	 * @param reduction a fração (0 a 1)
	 */
	public static void setFarDamageReduction(MinecraftServer server, UUID uuid, long session, double reduction) {
		EventSavedData.get(server).putJnpc(uuid, state(server, uuid, session).withFarDamageReduction(Math.clamp(reduction, 0.0, 1.0)));
	}

	/**
	 * O bônus de menos dano nas lutas longe da sessão atual do JNPC de um jogador (Pedido de Socorro).
	 * Lido pelo FarCombat, que pode estar rodando no próprio JNPC ou no jogador real no login (a ficha
	 * do JNPC ainda existe nessa hora: o login só a apaga depois do cálculo longe).
	 *
	 * @param server o servidor
	 * @param uuid   o UUID do jogador
	 * @return a fração (0 = sem bônus, ou sem ficha)
	 */
	public static double farDamageReduction(MinecraftServer server, UUID uuid) {
		return JnpcSavedData.get(server).get(uuid).map(record -> state(server, record).farDamageReduction()).orElse(0.0);
	}
}
