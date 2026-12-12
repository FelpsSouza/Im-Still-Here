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
package dev.istillhere.event;

import dev.istillhere.config.IStillHereConfig;
import dev.istillhere.data.EventRecord;
import dev.istillhere.data.EventSavedData;
import dev.istillhere.data.JnpcEventState;
import dev.istillhere.data.JnpcRecord;
import dev.istillhere.data.JnpcSavedData;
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
		return state.eventsThisSession() < IStillHereConfig.EVENTS_MAX_PER_SESSION.get()
				&& state.countThisSession(event) < maxThisSession
				&& now >= state.readyAt(event);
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
