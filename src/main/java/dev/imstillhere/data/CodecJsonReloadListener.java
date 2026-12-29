/*
 * CodecJsonReloadListener.java: base dos leitores de dados do mod que vêm de datapack em JSON (falas do
 * JNPC, apelidos de alvos, textos do Diário, regras de dragões...).
 *
 * LEITOR DE RECARGA ("reload listener"): um objeto que o jogo chama ao abrir o mundo e a cada /reload
 * para ler arquivos dos datapacks. Trabalha em duas partes: prepare (lê os arquivos, fora da thread do
 * servidor) e apply (troca os dados em uso, na thread do servidor).
 *
 * POR QUE EXISTE (port para a 1.21.1): na 26.1.2, o SimpleJsonResourceReloadListener do jogo já lia cada
 * JSON com um Codec (a "receita" de leitura) e entendia as condições do NeoForge ("neoforge:conditions",
 * ex.: "só se o mod X estiver carregado"). Na 1.21.1, ele só entrega o JSON cru. Esta classe faz na 1.21.1
 * o que a 26.1.2 fazia (o código segue o SimpleJsonResourceReloadListener da 26.1.2, conferido nos
 * fontes), para as classes do mod continuarem iguais: construtor com (Codec, pasta) e
 * apply(Map<id, valor>, ...).
 *
 * CONDIÇÕES: makeConditionalOps() (do NeoForge, herdado de ContextAwareReloadListener) cria um leitor de
 * JSON que conhece o contexto das condições; createConditionalCodec embrulha o Codec para que um arquivo
 * com condição falsa seja pulado (vira "vazio") em vez de dar erro.
 *
 * CONEXÕES: base de TargetAliases, HuntTargetAliases, JnpcMessages, JournalTexts e DragonRules. O
 * ApothMobs usa só o scanDirectory (ele lê várias pastas).
 */
package dev.imstillhere.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import dev.imstillhere.ImStillHere;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.conditions.ConditionalOps;

/**
 * Leitor de uma pasta de JSON do datapack, um arquivo por valor, lido por um Codec.
 *
 * @param <T> o tipo de cada arquivo lido
 */
public abstract class CodecJsonReloadListener<T> extends SimplePreparableReloadListener<Map<ResourceLocation, T>> {

	/** A receita de leitura de cada arquivo. */
	private final Codec<T> codec;

	/** A pasta e a extensão (FileToIdConverter.json("pasta") = data/&lt;namespace&gt;/pasta/*.json). */
	private final FileToIdConverter lister;

	/**
	 * Cria o leitor.
	 *
	 * @param codec  a receita de leitura de cada arquivo
	 * @param lister a pasta (ex.: {@code FileToIdConverter.json("jnpc_messages")})
	 */
	protected CodecJsonReloadListener(Codec<T> codec, FileToIdConverter lister) {
		this.codec = codec;
		this.lister = lister;
	}

	/**
	 * Lê todos os arquivos da pasta, em todos os namespaces (thread de recarga).
	 *
	 * @param manager  acesso aos arquivos dos datapacks
	 * @param profiler medidor de desempenho do jogo (não usado)
	 * @return arquivo (namespace:caminho sem a pasta e sem ".json") → valor lido
	 */
	@Override
	protected Map<ResourceLocation, T> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<ResourceLocation, T> result = new HashMap<>();
		scanDirectory(manager, this.lister, this.makeConditionalOps(), this.codec, result);
		return result;
	}

	/**
	 * Lê uma pasta de JSON com um Codec, pulando arquivos com condição falsa. Arquivos com erro são
	 * pulados com uma mensagem no log (um arquivo ruim não impede os outros).
	 *
	 * @param manager acesso aos arquivos
	 * @param lister  a pasta
	 * @param ops     o leitor de JSON (com o contexto das condições: ver makeConditionalOps)
	 * @param codec   a receita de leitura
	 * @param result  onde pôr o que foi lido (arquivo → valor)
	 * @param <V>     o tipo de cada arquivo
	 */
	public static <V> void scanDirectory(ResourceManager manager, FileToIdConverter lister, DynamicOps<JsonElement> ops,
			Codec<V> codec, Map<ResourceLocation, V> result) {
		var conditionalCodec = ConditionalOps.createConditionalCodec(codec);
		for (Map.Entry<ResourceLocation, Resource> entry : lister.listMatchingResources(manager).entrySet()) {
			ResourceLocation location = entry.getKey();
			ResourceLocation id = lister.fileToId(location);
			try (Reader reader = entry.getValue().openAsReader()) {
				conditionalCodec.parse(ops, JsonParser.parseReader(reader)).ifSuccess(parsed -> {
					// Vazio = as condições do arquivo não valem (ex.: o mod exigido não está carregado).
					if (parsed.isPresent() && result.putIfAbsent(id, parsed.get()) != null) {
						ImStillHere.LOGGER.error("Duplicate data file ignored with ID {}", id);
					}
				}).ifError(error -> ImStillHere.LOGGER.error("Couldn't parse data file '{}' from '{}': {}", id, location, error.message()));
			} catch (IllegalArgumentException | IOException | JsonParseException e) {
				ImStillHere.LOGGER.error("Couldn't parse data file '{}' from '{}'", id, location, e);
			}
		}
	}
}
