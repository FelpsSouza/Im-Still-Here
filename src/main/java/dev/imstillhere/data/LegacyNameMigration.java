/*
 * LegacyNameMigration.java: a ponte entre o nome antigo do mod e o nome novo.
 *
 * POR QUE EXISTE: até a versão 0.6.0-alpha o mod se chamava "I Still Here", com o ID interno
 * "i_still_here". Em 2026-12-12 ele passou a se chamar "I'm Still Here", com o ID "im_still_here".
 * O ID do mod não é só um nome: ele vai parar dentro dos mundos salvos. Sem esta classe, um mundo
 * que já usava o 0.6.0-alpha perderia, ao atualizar o mod:
 *  - os attachments dos jogadores (bolsa de expedição, estado da expedição, Diário...), gravados no
 *    playerdata/<uuid>.dat com nomes como "i_still_here:expedition_bag";
 *  - os arquivos de dados do mundo (world/data/i_still_here/jnpcs.dat e outros), que guardam os
 *    JNPCs longe, os baús temporários, os lugares de expedição e os eventos;
 *  - o arquivo de configuração (config/i_still_here-server.toml), com os ajustes do host;
 *  - os dados guardados dentro dos livros (To Do List e Diário de Expedição), na "pasta"
 *    "i_still_here" do CUSTOM_DATA do item;
 *  - as marcas em blocos e monstros ("i_still_here:placed" e "i_still_here.ambush").
 *
 * COMO FUNCIONA: cada caso é lido pelo nome novo e, se não existir, pelo antigo. Na próxima gravação
 * o jogo já grava pelo nome novo, então a conversão acontece sozinha, sem passo manual. Os arquivos
 * antigos (config e .dat) são COPIADOS, nunca apagados: se algo der errado, o original continua lá.
 *
 * CONEXÕES: chamada por ImStillHere (config, no construtor; arquivos do mundo, no
 * ServerAboutToStartEvent), por ModAttachments (apelidos dos attachments), por ToDoListBook e
 * JournalBook (pasta do livro), por ExpeditionPlaces (marca de bloco colocado) e por SosEvents
 * (etiqueta dos monstros da emboscada).
 *
 * QUANDO REMOVER: quando não houver mais mundos do 0.6.0-alpha em uso (por exemplo, depois do
 * lançamento da versão 1.0). Até lá, não apague: o custo é quase nenhum.
 *
 * PORT PARA A 1.21.1: o 0.6.0-alpha só existiu na 26.1.2, e um mundo da 26.1.2 não abre na 1.21.1. Então,
 * na 1.21.1, esta ponte não deve encontrar nada para converter. Ela foi mantida (adaptada para compilar)
 * para não mudar comportamento durante o port.
 * TODO(port-1.21.1): perguntar ao usuário se esta classe pode ser removida na 1.21.1.
 */
package dev.imstillhere.data;

import dev.imstillhere.ImStillHere;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Conversão dos dados gravados com o nome antigo do mod ("i_still_here") para o nome novo.
 */
public final class LegacyNameMigration {

	/** O ID antigo do mod, usado até a versão 0.6.0-alpha (antes de 2026-12-12). Não mude. */
	public static final String LEGACY_MOD_ID = "i_still_here";

	/**
	 * Os tipos de config que o mod registra. O NeoForge dá a cada um o arquivo
	 * {@code config/<id do mod>-<tipo>.toml} (ex.: {@code im_still_here-server.toml}).
	 */
	private static final List<String> CONFIG_TYPES = List.of("server", "client");

	/** Marca antiga dos blocos suspeitos colocados por alguém (ver ExpeditionPlaces.PLACED_MARK). */
	public static final String LEGACY_PLACED_MARK = LEGACY_MOD_ID + ":placed";

	/** Etiqueta antiga dos monstros da emboscada (ver SosEvents.AMBUSH_TAG). */
	public static final String LEGACY_AMBUSH_TAG = LEGACY_MOD_ID + ".ambush";

	private LegacyNameMigration() {
	}

	// ------------------------------------------------------------------------------------------
	// Config
	// ------------------------------------------------------------------------------------------

	/**
	 * Copia os arquivos de config com o nome antigo para o nome novo, se o novo ainda não existir.
	 *
	 * <p>Chamado no construtor de ImStillHere, ANTES de registrar a config: o NeoForge lê o arquivo
	 * depois (a config do servidor, no ServerAboutToStartEvent), e a cópia precisa já estar lá, senão
	 * ele cria um arquivo novo com os valores padrão e os ajustes do host se perdem.
	 *
	 * <p>Erros de disco não derrubam o jogo: só ficam no log, e o mod segue com a config padrão.
	 */
	public static void copyLegacyConfigs() {
		Path configDir = FMLPaths.CONFIGDIR.get();
		for (String type : CONFIG_TYPES) {
			Path legacy = configDir.resolve(LEGACY_MOD_ID + "-" + type + ".toml");
			Path current = configDir.resolve(ImStillHere.MOD_ID + "-" + type + ".toml");
			copyIfMissing(legacy, current);
		}
	}

	// ------------------------------------------------------------------------------------------
	// Attachments
	// ------------------------------------------------------------------------------------------

	/**
	 * Cria um "apelido" (alias) com o nome antigo para cada attachment do mod.
	 *
	 * <p>ALIAS DE REGISTRO: o NeoForge deixa dizer "quem procurar i_still_here:x, entregue
	 * im_still_here:x". Ao ler o playerdata antigo, o NeoForge procura o attachment pelo nome gravado
	 * (AttachmentHolder.deserializeAttachments chama getValue no registro, e o getValue segue os apelidos).
	 * Ao gravar de novo, usa o nome novo. Assim a bolsa e o resto chegam inteiros.
	 *
	 * <p>ORDEM: precisa ser chamado depois de todos os {@code register(...)} e antes do RegisterEvent
	 * (o DeferredRegister recusa apelidos depois). ModAttachments.register chama este método logo antes
	 * de ligar o registro ao event bus.
	 *
	 * @param register o DeferredRegister dos attachments, já com todos os pedidos feitos
	 */
	public static void addLegacyAliases(DeferredRegister<?> register) {
		for (var entry : register.getEntries()) {
			ResourceLocation current = entry.getId();
			register.addAlias(ResourceLocation.fromNamespaceAndPath(LEGACY_MOD_ID, current.getPath()), current);
		}
	}

	// ------------------------------------------------------------------------------------------
	// Arquivos do mundo (SavedData)
	// ------------------------------------------------------------------------------------------

	/**
	 * Copia os arquivos de dados do mundo da pasta antiga ({@code world/data/i_still_here}) para a nova
	 * ({@code world/data/im_still_here}), um por um, só os que ainda não existem na nova.
	 *
	 * <p>SAVED DATA: arquivos .dat que o jogo guarda na pasta "data" do mundo; o mod usa para os JNPCs
	 * longe (jnpcs.dat), baús temporários, lugares de expedição e eventos. O jogo só lê esses arquivos
	 * na primeira vez que o mod pede cada um, o que acontece depois que o servidor liga. Este evento
	 * (ServerAboutToStartEvent) dispara antes de o mundo carregar, então a cópia chega a tempo.
	 *
	 * @param event o evento "o servidor está para ligar", com o servidor
	 */
	public static void onServerAboutToStart(ServerAboutToStartEvent event) {
		// 1.21.1: não há LevelResource.DATA; a pasta "data" fica na raiz do mundo. Os arquivos novos do mod
		// ficam soltos nela, com o ID do mod na frente (ex.: im_still_here_jnpcs.dat; ver CodecSavedData).
		Path dataDir = event.getServer().getWorldPath(LevelResource.ROOT).resolve("data");
		Path legacyDir = dataDir.resolve(LEGACY_MOD_ID);
		if (!Files.isDirectory(legacyDir)) {
			return;
		}
		try (Stream<Path> files = Files.list(legacyDir)) {
			for (Path file : files.filter(Files::isRegularFile).toList()) {
				copyIfMissing(file, dataDir.resolve(ImStillHere.MOD_ID + "_" + file.getFileName().toString()));
			}
		} catch (IOException exception) {
			ImStillHere.LOGGER.error("Could not read the legacy data folder {}", legacyDir, exception);
		}
		// A pasta do radar (<mundo>/i_still_here/radar) fica de fora de propósito: é só uma ferramenta
		// de debug, e o servidor regrava o arquivo na pasta nova em poucos segundos.
	}

	// ------------------------------------------------------------------------------------------
	// Livros (CUSTOM_DATA)
	// ------------------------------------------------------------------------------------------

	/**
	 * Lê a "pasta" do mod dentro do CUSTOM_DATA de um item: a nova, ou a antiga se a nova não existir.
	 * Só leitura: não muda o item.
	 *
	 * @param root o CUSTOM_DATA do item (uma cópia)
	 * @param key o nome novo da pasta (o ID do mod)
	 * @return a pasta do mod (vazia se nenhuma das duas existir)
	 */
	public static CompoundTag readItemFolder(CompoundTag root, String key) {
		// 1.21.1: getCompound devolve uma pasta vazia (nova) quando o nome não existe.
		return root.contains(key, net.minecraft.nbt.Tag.TAG_COMPOUND) ? root.getCompound(key) : root.getCompound(LEGACY_MOD_ID);
	}

	/**
	 * Pega a "pasta" do mod para ALTERAR: igual a {@link #readItemFolder}, mas também tira a pasta
	 * antiga do item. Quem chama grava a pasta de volta com o nome novo, e o livro fica convertido.
	 *
	 * @param root o CUSTOM_DATA que está sendo alterado (dentro de CustomData.update)
	 * @param key o nome novo da pasta (o ID do mod)
	 * @return a pasta do mod, pronta para alterar e gravar com {@code root.put(key, ...)}
	 */
	public static CompoundTag takeItemFolder(CompoundTag root, String key) {
		CompoundTag folder = readItemFolder(root, key);
		root.remove(LEGACY_MOD_ID);
		return folder;
	}

	// ------------------------------------------------------------------------------------------
	// Monstros da emboscada
	// ------------------------------------------------------------------------------------------

	/**
	 * Diz se uma entidade tem a etiqueta, com o nome novo ou o antigo.
	 *
	 * @param entity a entidade
	 * @param tag a etiqueta com o nome novo
	 * @param legacyTag a mesma etiqueta com o nome antigo
	 * @return {@code true} se tiver qualquer uma das duas
	 */
	public static boolean hasTag(Entity entity, String tag, String legacyTag) {
		return entity.getTags().contains(tag) || entity.getTags().contains(legacyTag);
	}

	// ------------------------------------------------------------------------------------------
	// Apoio
	// ------------------------------------------------------------------------------------------

	/**
	 * Copia um arquivo se ele existe e o destino ainda não existe. Nunca sobrescreve nem apaga.
	 *
	 * @param from o arquivo com o nome antigo
	 * @param to o arquivo com o nome novo
	 */
	private static void copyIfMissing(Path from, Path to) {
		if (!Files.isRegularFile(from) || Files.exists(to)) {
			return;
		}
		try {
			Files.createDirectories(to.getParent());
			Files.copy(from, to);
			ImStillHere.LOGGER.info("Copied {} to {} (mod renamed from I Still Here)", from, to);
		} catch (IOException exception) {
			ImStillHere.LOGGER.error("Could not copy {} to {}", from, to, exception);
		}
	}
}
