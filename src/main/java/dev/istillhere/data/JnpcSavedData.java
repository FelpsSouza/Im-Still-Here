/*
 * JnpcSavedData.java: a lista de JNPCs ativos, salva junto com o mundo.
 *
 * Serve para o mod lembrar quais JNPCs existiam quando o servidor desligou (ou travou) e recriá-los
 * no próximo início (JnpcManager.onServerStarted). Cada item da lista é uma ficha (JnpcRecord).
 *
 * FILA (Fase 5, etapa 5): com o limite balance.max_jnpcs cheio, quem sai do servidor entra numa fila,
 * guardada no mesmo arquivo (campo "queue"). A ficha da fila é a do logout; quando abre uma vaga, o
 * JnpcManager cria o JNPC com ela. Entrar no servidor tira o jogador da fila.
 *
 * MORTOS (ferramenta de debug, 2026-12-09): a ficha normal some na morte do JNPC; uma "ficha de morto"
 * (DeadJnpc) fica no campo "dead" até o jogador entrar ou o JNPC ser ressuscitado pelo
 * /istillhere debug resurrect. Não entra na conta do limite de JNPCs (não está no mundo).
 *
 * Arquivo no disco: world/data/i_still_here/jnpcs.dat
 */
package dev.istillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.istillhere.IStillHere;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Lista de fichas de JNPC, guardada como "saved data" do mundo.
 *
 * <p><b>Saved data</b> é o jeito do jogo guardar dados que não pertencem a um bloco nem a uma entidade
 * (ex.: o placar, os raides). O jogo grava em NBT (o formato binário de dados salvos do Minecraft)
 * nas gravações automáticas e ao desligar, mas só se o objeto estiver marcado como "sujo"
 * ({@link #setDirty()}): por isso todo método que muda a lista chama {@code setDirty()}.
 *
 * <p>Na 26.1.2 existe um armazenamento do servidor inteiro ({@link MinecraftServer#getDataStorage()}),
 * independente das dimensões; é ele que guarda esta lista.
 */
public class JnpcSavedData extends SavedData {

	/** Codec da lista: no arquivo, um campo "jnpcs" com a lista de fichas. */
	public static final Codec<JnpcSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			JnpcRecord.CODEC.listOf().fieldOf("jnpcs").forGetter(data -> List.copyOf(data.records.values())),
			// Campo novo da Fase 5 (etapa 5): opcional, para arquivos antigos (sem fila) continuarem valendo.
			JnpcRecord.CODEC.listOf().optionalFieldOf("queue", List.of()).forGetter(data -> List.copyOf(data.queue.values())),
			// Campo novo de 2026-12-09 (ferramenta de debug): opcional pelo mesmo motivo. "lenient": uma ficha
			// de morto ilegível vira lista vazia em vez de impedir a leitura do arquivo inteiro.
			DeadJnpc.CODEC.listOf().lenientOptionalFieldOf("dead", List.of()).forGetter(data -> List.copyOf(data.dead.values()))
	).apply(instance, JnpcSavedData::new));

	/**
	 * Tipo do saved data: id (que vira o caminho do arquivo), como criar um vazio e como ler/gravar.
	 * O id {@code i_still_here:jnpcs} vira o arquivo {@code world/data/i_still_here/jnpcs.dat}.
	 * Sem conversor de versões (DataFixTypes): o NeoForge aceita isso oficialmente (comentário no
	 * próprio SavedDataType); se o formato mudar, os campos novos entram como opcionais no codec.
	 */
	public static final SavedDataType<JnpcSavedData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(IStillHere.MOD_ID, "jnpcs"), JnpcSavedData::new, CODEC);

	/** Fichas por UUID do jogador. LinkedHashMap mantém a ordem de criação (o /istillhere list fica estável). */
	private final Map<UUID, JnpcRecord> records = new LinkedHashMap<>();

	/** A fila (Fase 5, etapa 5), na ordem de chegada (LinkedHashMap mantém a ordem). */
	private final Map<UUID, JnpcRecord> queue = new LinkedHashMap<>();

	/** As fichas de morto (ferramenta de debug), na ordem das mortes. */
	private final Map<UUID, DeadJnpc> dead = new LinkedHashMap<>();

	/** Cria uma lista vazia (mundo novo ou mundo sem o arquivo ainda). */
	public JnpcSavedData() {
	}

	/**
	 * Cria a lista a partir das fichas lidas do disco (usado só pelo CODEC).
	 *
	 * @param loaded fichas lidas do arquivo
	 * @param queued fichas da fila lidas do arquivo
	 * @param deadList fichas de morto lidas do arquivo
	 */
	private JnpcSavedData(List<JnpcRecord> loaded, List<JnpcRecord> queued, List<DeadJnpc> deadList) {
		for (JnpcRecord record : loaded) {
			this.records.put(record.uuid(), record);
		}
		for (JnpcRecord record : queued) {
			this.queue.put(record.uuid(), record);
		}
		for (DeadJnpc entry : deadList) {
			this.dead.put(entry.uuid(), entry);
		}
	}

	/**
	 * Pega a lista do servidor, criando uma vazia se ainda não existir.
	 * Só funciona com o servidor já carregado (do evento "servidor ligando" em diante).
	 *
	 * @param server servidor atual
	 * @return a lista de JNPCs (sempre o mesmo objeto enquanto o servidor estiver ligado)
	 */
	public static JnpcSavedData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/**
	 * Adiciona ou substitui a ficha de um JNPC.
	 *
	 * @param record ficha nova
	 */
	public void put(JnpcRecord record) {
		this.records.put(record.uuid(), record);
		this.setDirty();
	}

	/**
	 * Tira a ficha de um JNPC da lista.
	 *
	 * @param uuid UUID do jogador
	 * @return a ficha removida, ou vazio se não havia
	 */
	public Optional<JnpcRecord> remove(UUID uuid) {
		JnpcRecord removed = this.records.remove(uuid);
		if (removed != null) {
			this.setDirty();
		}
		return Optional.ofNullable(removed);
	}

	/**
	 * @param uuid UUID do jogador
	 * @return a ficha do JNPC desse jogador, ou vazio
	 */
	public Optional<JnpcRecord> get(UUID uuid) {
		return Optional.ofNullable(this.records.get(uuid));
	}

	/**
	 * Procura uma ficha pelo nome do jogador, sem diferenciar maiúsculas (usado pelo /istillhere clear).
	 *
	 * @param name nome do jogador
	 * @return a ficha, ou vazio
	 */
	public Optional<JnpcRecord> findByName(String name) {
		return this.records.values().stream().filter(record -> record.name().equalsIgnoreCase(name)).findFirst();
	}

	/**
	 * Põe uma ficha no fim da fila (o jogador saiu com o limite de JNPCs cheio). Se ele já estava na
	 * fila, a ficha velha sai e a nova vai para o fim.
	 *
	 * @param record a ficha do logout
	 * @return a posição na fila (1 = o primeiro)
	 */
	public int enqueue(JnpcRecord record) {
		this.queue.remove(record.uuid());
		this.queue.put(record.uuid(), record);
		this.setDirty();
		return this.queue.size();
	}

	/**
	 * Tira um jogador da fila (ele entrou no servidor, ou virou JNPC).
	 *
	 * @param uuid UUID do jogador
	 * @return a ficha da fila, ou vazio se ele não estava nela
	 */
	public Optional<JnpcRecord> dequeue(UUID uuid) {
		JnpcRecord removed = this.queue.remove(uuid);
		if (removed != null) {
			this.setDirty();
		}
		return Optional.ofNullable(removed);
	}

	/** @return o primeiro da fila, ou vazio */
	public Optional<JnpcRecord> firstInQueue() {
		return this.queue.values().stream().findFirst();
	}

	/** @return a fila, na ordem, só para leitura */
	public Collection<JnpcRecord> queued() {
		return Collections.unmodifiableCollection(this.queue.values());
	}

	/**
	 * Guarda a ficha de morto de um JNPC (substitui uma anterior do mesmo jogador).
	 *
	 * @param entry a ficha de morto
	 */
	public void putDead(DeadJnpc entry) {
		this.dead.remove(entry.uuid());
		this.dead.put(entry.uuid(), entry);
		this.setDirty();
	}

	/**
	 * Tira a ficha de morto de um jogador (ele entrou no servidor, ou o JNPC foi ressuscitado).
	 *
	 * @param uuid UUID do jogador
	 * @return a ficha tirada, ou vazio se não havia
	 */
	public Optional<DeadJnpc> removeDead(UUID uuid) {
		DeadJnpc removed = this.dead.remove(uuid);
		if (removed != null) {
			this.setDirty();
		}
		return Optional.ofNullable(removed);
	}

	/**
	 * Procura uma ficha de morto pelo nome do jogador, sem diferenciar maiúsculas.
	 *
	 * @param name nome do jogador
	 * @return a ficha de morto, ou vazio
	 */
	public Optional<DeadJnpc> findDeadByName(String name) {
		return this.dead.values().stream().filter(entry -> entry.name().equalsIgnoreCase(name)).findFirst();
	}

	/** @return as fichas de morto, na ordem das mortes, só para leitura */
	public Collection<DeadJnpc> deadList() {
		return Collections.unmodifiableCollection(this.dead.values());
	}

	/** @return todas as fichas, só para leitura (para mudar, use put/remove) */
	public Collection<JnpcRecord> all() {
		return Collections.unmodifiableCollection(this.records.values());
	}
}
