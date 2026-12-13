/*
 * EventSavedData.java: os dados dos eventos (Fase 6), salvos junto com o mundo.
 *
 * Arquivo no disco: world/data/im_still_here/events.dat
 *
 * O QUE GUARDA (cresce evento a evento):
 *  - a ficha de eventos de cada JNPC (JnpcEventState), por UUID do jogador: contadores da sessão,
 *    cooldowns, bônus e registros para o Diário;
 *  - os Pedidos de Socorro em andamento (SosEvent, evento 1);
 *  - o cooldown de cada ajudante do Pedido de Socorro (events.sos_helper_cooldown_minutes), por UUID do
 *    ajudante. Fica aqui, e não no .dat do ajudante, porque o pedido pode acabar com ele offline;
 *  - as recompensas do Pedido de Socorro esperando o ajudante entrar no servidor (ele estava offline
 *    quando o pedido acabou bem): quantas, por UUID do ajudante. A recompensa é sorteada na entrega,
 *    com a sorte que ele tiver nessa hora;
 *  - o "kit de aviso" (chifre e foguetes) de cada JNPC longe, anotado quando ele saiu do mundo
 *    (SosEvent.Kit): com o JNPC em dados não há inventário para olhar;
 *  - o "lugar de antes" dos JNPCs que apareceram num pedido da situação B (SosEvent.Restore): ao sair do
 *    mundo de novo, eles voltam a ser dados ali (ver SosEvents.restoreFor);
 *  - a permissão do Acampamento (evento 4) de cada JNPC na sessão longe atual (CampGate): decidida na
 *    saída para longe, para a previsão do fim e o cálculo de verdade darem o mesmo resultado;
 *  - a tempestade dos Contratempos (evento 5) de cada JNPC longe (StormGate): o lugar pode ter tempestade?
 *    qual trovoada já foi sorteada? e a janela gravada, que fica definitiva no cálculo;
 *  - a permissão da Ajuda do golem (evento 8) de cada JNPC na sessão longe atual (GolemGate): decidida na
 *    saída para longe, com a vila perto do trabalho, pelo mesmo motivo do acampamento.
 *  - a Saudação (evento 10): quando cada jogador real pode ser saudado de novo por QUALQUER JNPC
 *    (greeting_ready_at). O cooldown do par JNPC-jogador fica na ficha de eventos do JNPC, com a chave
 *    "greeting@" + o UUID do jogador.
 *
 * SAVED DATA (lembrete; ver JnpcSavedData): dados do mundo que não pertencem a bloco nem entidade. O jogo
 * só grava se o objeto estiver "sujo" (setDirty), por isso todo método que muda algo chama setDirty().
 *
 * CONEXÕES: lida e mudada pela EventRules (regras comuns), pela SosEvents (Pedido de Socorro) e pela
 * CampEvent (Acampamento), pela MishapEvents (Contratempos), pela GolemHelpEvent (Ajuda do golem) e pela
 * Greeting (Saudação).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.imstillhere.ImStillHere;
import dev.imstillhere.event.SosEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Os dados dos eventos do mundo.
 */
public class EventSavedData extends SavedData {

	/**
	 * Codec do arquivo. UUIDUtil.STRING_CODEC grava o UUID como texto, porque as chaves de um mapa no
	 * NBT precisam ser textos. Todos os campos são opcionais: um arquivo antigo abre sem erro.
	 */
	public static final Codec<EventSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, JnpcEventState.CODEC).optionalFieldOf("jnpcs", Map.of()).forGetter(data -> Map.copyOf(data.jnpcs)),
			// "lenient": um pedido que não pode ser lido (ex.: dimensão de um mod removido) some da lista em vez
			// de o arquivo inteiro falhar.
			SosEvent.CODEC.listOf().lenientOptionalFieldOf("sos", List.of()).forGetter(data -> List.copyOf(data.sos)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("helper_ready_at", Map.of())
					.forGetter(data -> Map.copyOf(data.helperReadyAt)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("pending_rewards", Map.of())
					.forGetter(data -> Map.copyOf(data.pendingRewards)),
			// "lenient": um kit com um item de mod removido vale "sem kit" em vez de o arquivo falhar.
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, SosEvent.Kit.CODEC).lenientOptionalFieldOf("alert_kits", Map.of())
					.forGetter(data -> Map.copyOf(data.alertKits)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, SosEvent.Restore.CODEC).lenientOptionalFieldOf("returning", Map.of())
					.forGetter(data -> Map.copyOf(data.returning)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, CampGate.CODEC).lenientOptionalFieldOf("camps", Map.of())
					.forGetter(data -> Map.copyOf(data.camps)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, StormGate.CODEC).lenientOptionalFieldOf("storms", Map.of())
					.forGetter(data -> Map.copyOf(data.storms)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, GolemGate.CODEC).lenientOptionalFieldOf("golems", Map.of())
					.forGetter(data -> Map.copyOf(data.golems)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("greeting_ready_at", Map.of())
					.forGetter(data -> Map.copyOf(data.greetingReadyAt))
	).apply(instance, EventSavedData::new));

	/** Tipo do saved data: o id {@code im_still_here:events} vira o arquivo {@code world/data/im_still_here/events.dat}. */
	public static final SavedDataType<EventSavedData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(ImStillHere.MOD_ID, "events"), EventSavedData::new, CODEC);

	/** Fichas de eventos por UUID do jogador do JNPC. */
	private final Map<UUID, JnpcEventState> jnpcs = new HashMap<>();

	/** Pedidos de Socorro em andamento (no máximo um por JNPC). */
	private final List<SosEvent> sos = new ArrayList<>();

	/** Cooldown dos ajudantes: quando cada um pode ganhar de novo (relógio do mundo). */
	private final Map<UUID, Long> helperReadyAt = new HashMap<>();

	/** Recompensas esperando o ajudante entrar: quantas, por UUID do ajudante. */
	private final Map<UUID, Integer> pendingRewards = new HashMap<>();

	/** Kit de aviso de cada JNPC longe, por UUID do jogador. */
	private final Map<UUID, SosEvent.Kit> alertKits = new HashMap<>();

	/** Lugar de antes dos JNPCs que apareceram num pedido da situação B, por UUID do jogador. */
	private final Map<UUID, SosEvent.Restore> returning = new HashMap<>();

	/** Permissão do acampamento (evento 4) da sessão longe de cada JNPC, por UUID do jogador. */
	private final Map<UUID, CampGate> camps = new HashMap<>();

	/** Tempestade dos Contratempos (evento 5) da sessão longe de cada JNPC, por UUID do jogador. */
	private final Map<UUID, StormGate> storms = new HashMap<>();

	/** Permissão da Ajuda do golem (evento 8) da sessão longe de cada JNPC, por UUID do jogador. */
	private final Map<UUID, GolemGate> golems = new HashMap<>();

	/**
	 * Saudação (evento 10): quando cada jogador real pode ser saudado de novo por QUALQUER JNPC (relógio do
	 * mundo; events.greeting_any_jnpc_cooldown_minutes), por UUID do jogador saudado.
	 */
	private final Map<UUID, Long> greetingReadyAt = new HashMap<>();

	/** Cria os dados vazios (mundo novo ou sem o arquivo ainda). */
	public EventSavedData() {
	}

	/**
	 * Cria os dados a partir do arquivo (usado só pelo CODEC).
	 *
	 * @param jnpcs          as fichas lidas
	 * @param sos            os pedidos lidos
	 * @param helperReadyAt  os cooldowns dos ajudantes lidos
	 * @param pendingRewards as recompensas pendentes lidas
	 * @param alertKits      os kits de aviso lidos
	 * @param returning      os lugares de antes lidos
	 * @param camps          as permissões do acampamento lidas
	 * @param storms         as tempestades lidas
	 * @param golems         as permissões da Ajuda do golem lidas
	 * @param greetingReadyAt os cooldowns da Saudação por jogador saudado lidos
	 */
	private EventSavedData(Map<UUID, JnpcEventState> jnpcs, List<SosEvent> sos, Map<UUID, Long> helperReadyAt,
			Map<UUID, Integer> pendingRewards, Map<UUID, SosEvent.Kit> alertKits, Map<UUID, SosEvent.Restore> returning,
			Map<UUID, CampGate> camps, Map<UUID, StormGate> storms, Map<UUID, GolemGate> golems, Map<UUID, Long> greetingReadyAt) {
		this.jnpcs.putAll(jnpcs);
		this.sos.addAll(sos);
		this.helperReadyAt.putAll(helperReadyAt);
		this.pendingRewards.putAll(pendingRewards);
		this.alertKits.putAll(alertKits);
		this.returning.putAll(returning);
		this.camps.putAll(camps);
		this.storms.putAll(storms);
		this.golems.putAll(golems);
		this.greetingReadyAt.putAll(greetingReadyAt);
	}

	/**
	 * Pega os dados do servidor, criando vazios se ainda não existirem.
	 *
	 * @param server o servidor
	 * @return os dados (sempre o mesmo objeto enquanto o servidor estiver ligado)
	 */
	public static EventSavedData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/**
	 * A ficha de eventos de um JNPC, como está gravada (sem conferir a sessão; ver EventRules.state).
	 *
	 * @param uuid o UUID do jogador
	 * @return a ficha, ou {@link JnpcEventState#EMPTY}
	 */
	public JnpcEventState jnpc(UUID uuid) {
		return this.jnpcs.getOrDefault(uuid, JnpcEventState.EMPTY);
	}

	/**
	 * Grava a ficha de eventos de um JNPC.
	 *
	 * @param uuid  o UUID do jogador
	 * @param state a ficha nova
	 */
	public void putJnpc(UUID uuid, JnpcEventState state) {
		this.jnpcs.put(uuid, state);
		this.setDirty();
	}

	/**
	 * Zera todos os cooldowns em andamento (comando de teste /ish debug cooldowns clear): o de cada evento
	 * de cada JNPC e o cooldown de ajudante do Pedido de Socorro. Não mexe na contagem da sessão, nos
	 * registros do Diário nem nas permissões já decididas de uma sessão longe em curso (acampamento,
	 * tempestade, golem: decididas na saída para longe).
	 *
	 * @return quantos cooldowns foram apagados
	 */
	public int clearCooldowns() {
		int cleared = this.helperReadyAt.size() + this.greetingReadyAt.size();
		for (Map.Entry<UUID, JnpcEventState> entry : this.jnpcs.entrySet()) {
			cleared += entry.getValue().readyAt().size();
			entry.setValue(entry.getValue().withoutCooldowns());
		}
		this.helperReadyAt.clear();
		this.greetingReadyAt.clear();
		this.setDirty();
		return cleared;
	}

	/**
	 * Saudação (evento 10): quando um jogador pode ser saudado de novo por qualquer JNPC.
	 *
	 * @param player o UUID do jogador real
	 * @return o relógio do mundo (0 = já pode)
	 */
	public long greetingReadyAt(UUID player) {
		return this.greetingReadyAt.getOrDefault(player, 0L);
	}

	/**
	 * Saudação (evento 10): grava quando um jogador pode ser saudado de novo por qualquer JNPC.
	 *
	 * @param player  o UUID do jogador real
	 * @param readyAt o relógio do mundo
	 */
	public void setGreetingReadyAt(UUID player, long readyAt) {
		this.greetingReadyAt.put(player, readyAt);
		this.setDirty();
	}

	/** @return os pedidos de socorro em andamento, só para leitura (para mudar, use addSos/removeSos) */
	public List<SosEvent> sos() {
		return Collections.unmodifiableList(this.sos);
	}

	/**
	 * O pedido de socorro em andamento de um JNPC.
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return o pedido, ou vazio
	 */
	public Optional<SosEvent> sosOf(UUID jnpc) {
		return this.sos.stream().filter(event -> event.jnpc().equals(jnpc)).findFirst();
	}

	/**
	 * Acrescenta um pedido de socorro (um JNPC só tem um de cada vez: o antigo, se houver, sai).
	 *
	 * @param event o pedido
	 */
	public void addSos(SosEvent event) {
		this.sos.removeIf(other -> other.jnpc().equals(event.jnpc()));
		this.sos.add(event);
		this.setDirty();
	}

	/**
	 * Tira um pedido de socorro da lista.
	 *
	 * @param event o pedido
	 */
	public void removeSos(SosEvent event) {
		if (this.sos.remove(event)) {
			this.setDirty();
		}
	}

	/**
	 * Quando um ajudante pode ganhar outra recompensa.
	 *
	 * @param helper o UUID do ajudante
	 * @return o relógio do mundo (0 = já pode)
	 */
	public long helperReadyAt(UUID helper) {
		return this.helperReadyAt.getOrDefault(helper, 0L);
	}

	/**
	 * Grava o cooldown de um ajudante.
	 *
	 * @param helper  o UUID do ajudante
	 * @param readyAt quando ele pode ganhar de novo (relógio do mundo)
	 */
	public void setHelperReadyAt(UUID helper, long readyAt) {
		this.helperReadyAt.put(helper, readyAt);
		this.setDirty();
	}

	/**
	 * Acrescenta uma recompensa à espera de um ajudante offline.
	 *
	 * @param helper o UUID do ajudante
	 */
	public void addPendingReward(UUID helper) {
		this.pendingRewards.merge(helper, 1, Integer::sum);
		this.setDirty();
	}

	/**
	 * Tira as recompensas à espera de um ajudante (ele entrou e vai recebê-las agora).
	 *
	 * @param helper o UUID do ajudante
	 * @return quantas havia (0 se nenhuma)
	 */
	public int takePendingRewards(UUID helper) {
		Integer count = this.pendingRewards.remove(helper);
		if (count != null) {
			this.setDirty();
		}
		return count == null ? 0 : count;
	}

	/**
	 * O kit de aviso anotado de um JNPC longe.
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return o kit, ou {@link SosEvent.Kit#NONE}
	 */
	public SosEvent.Kit alertKit(UUID jnpc) {
		return this.alertKits.getOrDefault(jnpc, SosEvent.Kit.NONE);
	}

	/**
	 * Grava o kit de aviso de um JNPC (ele está saindo do mundo).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @param kit  o kit
	 */
	public void putAlertKit(UUID jnpc, SosEvent.Kit kit) {
		this.alertKits.put(jnpc, kit);
		this.setDirty();
	}

	/**
	 * O lugar de antes de um JNPC que apareceu num pedido da situação B.
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return o lugar, ou vazio
	 */
	public Optional<SosEvent.Restore> returning(UUID jnpc) {
		return Optional.ofNullable(this.returning.get(jnpc));
	}

	/**
	 * Grava o lugar de antes de um JNPC (ele acabou de aparecer no ponto de um pedido da situação B).
	 *
	 * @param jnpc    o UUID do jogador do JNPC
	 * @param restore o lugar
	 */
	public void putReturning(UUID jnpc, SosEvent.Restore restore) {
		this.returning.put(jnpc, restore);
		this.setDirty();
	}

	/**
	 * Esquece o lugar de antes de um JNPC (ele voltou ao mundo, foi para casa, morreu ou o jogador entrou).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return o lugar esquecido, ou vazio
	 */
	public Optional<SosEvent.Restore> removeReturning(UUID jnpc) {
		SosEvent.Restore removed = this.returning.remove(jnpc);
		if (removed != null) {
			this.setDirty();
		}
		return Optional.ofNullable(removed);
	}

	/**
	 * A permissão do acampamento gravada de um JNPC (de qualquer sessão longe; quem lê confere o farSince).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return a permissão, ou vazio
	 */
	public Optional<CampGate> camp(UUID jnpc) {
		return Optional.ofNullable(this.camps.get(jnpc));
	}

	/**
	 * Grava a permissão do acampamento de um JNPC (troca a anterior).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @param gate a permissão
	 */
	public void putCamp(UUID jnpc, CampGate gate) {
		this.camps.put(jnpc, gate);
		this.setDirty();
	}

	/**
	 * Apaga a permissão do acampamento de um JNPC (a sessão longe foi aplicada).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 */
	public void removeCamp(UUID jnpc) {
		if (this.camps.remove(jnpc) != null) {
			this.setDirty();
		}
	}

	/**
	 * A tempestade gravada de um JNPC (de qualquer sessão longe; quem lê confere a sessão e o farSince).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return a tempestade, ou vazio
	 */
	public Optional<StormGate> storm(UUID jnpc) {
		return Optional.ofNullable(this.storms.get(jnpc));
	}

	/**
	 * Todas as tempestades gravadas, para a conferência do clima a cada segundo (cópia: pode ser mudada
	 * durante a volta).
	 *
	 * @return cópia do mapa UUID → tempestade
	 */
	public Map<UUID, StormGate> storms() {
		return Map.copyOf(this.storms);
	}

	/**
	 * Grava a tempestade de um JNPC (troca a anterior).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @param gate a tempestade
	 */
	public void putStorm(UUID jnpc, StormGate gate) {
		this.storms.put(jnpc, gate);
		this.setDirty();
	}

	/**
	 * Apaga a tempestade de um JNPC (sessão acabou ou o lugar não pode ter tempestade).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 */
	public void removeStorm(UUID jnpc) {
		if (this.storms.remove(jnpc) != null) {
			this.setDirty();
		}
	}

	/**
	 * A permissão da Ajuda do golem gravada de um JNPC (de qualquer sessão longe; quem lê confere o farSince).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @return a permissão, ou vazio
	 */
	public Optional<GolemGate> golem(UUID jnpc) {
		return Optional.ofNullable(this.golems.get(jnpc));
	}

	/**
	 * Grava a permissão da Ajuda do golem de um JNPC (troca a anterior).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 * @param gate a permissão
	 */
	public void putGolem(UUID jnpc, GolemGate gate) {
		this.golems.put(jnpc, gate);
		this.setDirty();
	}

	/**
	 * Apaga a permissão da Ajuda do golem de um JNPC (a sessão longe foi aplicada).
	 *
	 * @param jnpc o UUID do jogador do JNPC
	 */
	public void removeGolem(UUID jnpc) {
		if (this.golems.remove(jnpc) != null) {
			this.setDirty();
		}
	}
}
