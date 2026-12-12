/*
 * JournalTexts.java: os TRECHOS de texto do Diário de Expedição (Fase 6, evento 2), lidos de arquivos de
 * dados, para o host e outros mods mudarem, traduzirem ou acrescentarem trechos sem mexer no código.
 *
 * COMO O TEXTO É GERADO (decisão do usuário em 2026-12-10, sem IA): o Diário é montado em PARTES
 * (abertura, tarefas, itens, lutas, expedição, eventos, árvore pela metade, morte, despedida...). Cada
 * parte tem SITUAÇÕES (ex.: nenhuma luta, poucas, muitas), e cada situação é uma CHAVE deste arquivo, com
 * várias VERSÕES do mesmo trecho. O mod escolhe a chave pelos fatos da sessão, sorteia uma versão (com a
 * semente fixa da sessão, para o texto não mudar a cada login) e troca as LACUNAS ({count}, {mob},
 * {place}...) pelos valores reais. Chave sem nenhuma versão = a parte é pulada.
 *
 * ONDE FICAM OS TRECHOS: dentro de um datapack (ou do próprio mod), em
 *   data/<qualquer_namespace>/jnpc_journal/<qualquer_nome>.json
 * O do mod é data/im_still_here/jnpc_journal/default.json (português, primeira pessoa, bem-humorado).
 * As regras de soma e troca são as mesmas das falas (JnpcMessages): os arquivos somam as versões de cada
 * chave; um arquivo de mesmo caminho substitui o do mod; "replace": true apaga as versões que vieram antes
 * dele nas chaves que ele traz.
 *
 * FORMATO:
 *   { "replace": false,
 *     "texts": { "monsters.none": ["versão 1", "versão 2"], "monsters.few": ["..."] } }
 *
 * RECARGA: lido ao abrir o mundo e de novo no /reload ("reload listener", como as falas).
 *
 * CONEXÕES: inscrito em ImStillHere; usado pela montagem do livro (JournalBook).
 */
package dev.imstillhere.journal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.imstillhere.ImStillHere;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Leitor dos arquivos de trechos do Diário e os trechos já lidos, por chave.
 */
public final class JournalTexts extends SimpleJsonResourceReloadListener<JournalTexts.TextFile> {

	/**
	 * As chaves que o código usa (para avisar no log de uma chave escrita errada num datapack). A lista
	 * completa, com as lacunas de cada uma, está no GUIA_DO_CODIGO.md e no próprio default.json.
	 */
	private static final Set<String> KNOWN_KEYS = Set.of(
			"cover", "header", "opening.short", "opening.medium", "opening.long",
			"task.patrol", "task.gather", "task.hunt", "task.follow", "task.expedition", "task.none",
			"items.none", "items.some", "blocks.some", "monsters.none", "monsters.few", "monsters.many", "animals.some",
			"food.none", "food.some", "deposits.some", "deposits.temporary", "far.some", "trips.home",
			"expedition.departure", "expedition.departure_unknown", "expedition.work", "expedition.loot_none", "expedition.loot_some",
			"expedition.chests", "expedition.fights_none", "expedition.fights_some", "expedition.return_home",
			"expedition.return_interrupted", "expedition.return_died",
			"event.sos.success", "event.sos.success_helpers", "event.sos.died", "event.sos.abandoned", "event.sos.expired",
			"event.sos.cancelled", "event.treasure_map.chest", "event.treasure_map.found",
			"event.camp.rested", "event.camp.rested_full", "event.camp.attacked", "event.camp.attacked_full",
			"event.mishap_storm.sheltered", "event.mishap_storm.sheltered_snow", "event.mishap_storm.attacked",
			"event.mishap_storm.attacked_snow", "event.mishap_lost.lost", "event.mishap_lost.lost_unknown", "event.mishap_lost.lost_home",
			"event.exploration_find.found",
			"event.excavation.found",
			"event.golem_help.helped", "event.golem_help.helped_full", "event.golem_help.base", "event.golem_help.base_full",
			"event.triumphant_return.expedition", "event.triumphant_return.expedition_nothing", "event.triumphant_return.stacks",
			"event.triumphant_return.stacks_nothing", "event.triumphant_return.signal.horn_rockets", "event.triumphant_return.signal.horn",
			"event.triumphant_return.signal.rockets", "event.triumphant_return.signal.none", "event.triumphant_return.villagers",
			"event.greeting.greeting", "event.greeting.reply", "event.greeting.again",
			"event.generic",
			"half_tree", "death.lost", "death.kept", "death.grave", "closing", "closing.death",
			"notices.title", "older.title", "older.line", "older.expedition", "older.event", "older.greeting", "older.death", "older.half_tree");

	/** Fim da chave da versão no singular de um trecho com número (ex.: "monsters.few.one"). */
	public static final String ONE_SUFFIX = ".one";

	/**
	 * Diz se uma chave é usada pelo código: uma da lista ou a versão no singular (".one") de uma delas.
	 *
	 * @param key a chave
	 * @return {@code true} se o código a usa
	 */
	private static boolean isKnown(String key) {
		return KNOWN_KEYS.contains(key)
				|| key.endsWith(ONE_SUFFIX) && KNOWN_KEYS.contains(key.substring(0, key.length() - ONE_SUFFIX.length()));
	}

	/** Nome deste leitor no NeoForge (aparece no log se algo der errado). */
	public static final Identifier ID = Identifier.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_journal");

	/** Pasta dos arquivos dentro de data/&lt;namespace&gt;/. */
	private static final String FOLDER = "jnpc_journal";

	/**
	 * Os trechos atuais: chave → versões. "volatile" porque o mapa é trocado inteiro na thread de recarga e
	 * lido na thread do servidor (a troca fica visível na hora).
	 */
	private static volatile Map<String, List<String>> texts = Map.of();

	/**
	 * O conteúdo de um arquivo de trechos.
	 *
	 * @param replace {@code true} = apaga as versões lidas antes deste arquivo nas chaves que ele traz
	 * @param texts   chave → versões
	 */
	public record TextFile(boolean replace, Map<String, List<String>> texts) {
		/** Codec: "receita" para converter o JSON neste objeto ("replace" é opcional, padrão false). */
		public static final Codec<TextFile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.BOOL.optionalFieldOf("replace", false).forGetter(TextFile::replace),
				Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).fieldOf("texts").forGetter(TextFile::texts)
		).apply(instance, TextFile::new));
	}

	/** Cria o leitor, dizendo à classe-base o Codec e a pasta. Chamado a cada recarga. */
	private JournalTexts() {
		super(TextFile.CODEC, FileToIdConverter.json(FOLDER));
	}

	/**
	 * Evento do NeoForge "inscreva os seus leitores de dados": ao abrir o mundo e a cada /reload.
	 *
	 * @param event o evento
	 */
	public static void onAddReloadListeners(AddServerReloadListenersEvent event) {
		event.addListener(ID, new JournalTexts());
	}

	/**
	 * Junta os arquivos lidos e põe o resultado no lugar do antigo. Chamado pelo jogo depois de ler.
	 *
	 * @param files           arquivo (namespace:nome) → conteúdo
	 * @param resourceManager acesso aos arquivos (não usado aqui)
	 * @param profiler        medidor de desempenho do jogo (não usado aqui)
	 */
	@Override
	protected void apply(Map<Identifier, TextFile> files, ResourceManager resourceManager, ProfilerFiller profiler) {
		Map<String, List<String>> merged = new HashMap<>();
		// TreeMap: ordem alfabética, para o "replace" ter o mesmo efeito em qualquer servidor.
		for (Map.Entry<Identifier, TextFile> file : new TreeMap<>(files).entrySet()) {
			for (Map.Entry<String, List<String>> entry : file.getValue().texts().entrySet()) {
				if (!isKnown(entry.getKey())) {
					ImStillHere.LOGGER.warn("Unknown journal text key \"{}\" in {}", entry.getKey(), file.getKey());
				}
				List<String> list = merged.computeIfAbsent(entry.getKey(), key -> new ArrayList<>());
				if (file.getValue().replace()) {
					list.clear();
				}
				list.addAll(entry.getValue());
			}
		}
		Map<String, List<String>> frozen = new HashMap<>();
		merged.forEach((key, list) -> frozen.put(key, List.copyOf(list)));
		texts = Map.copyOf(frozen);
		ImStillHere.LOGGER.info("Loaded journal texts from {} file(s): {} key(s)", files.size(), frozen.size());
	}

	/**
	 * Sorteia uma versão de uma chave.
	 *
	 * <p>ARMADILHA DO SORTEIO FIXO: o sorteador é o da sessão (semente gravada). Cada chamada avança o
	 * sorteio; por isso a montagem do livro precisa pedir as partes sempre na mesma ordem para o texto sair
	 * igual a cada login. Uma chave sem versões não consome número nenhum (o resto continua igual).
	 *
	 * @param key    a chave (ex.: "monsters.few")
	 * @param random o sorteador da sessão
	 * @return a versão, ou {@code null} se a chave não tem versões (a parte é pulada)
	 */
	public static @Nullable String pick(String key, RandomSource random) {
		List<String> list = texts.getOrDefault(key, List.of());
		if (list.isEmpty()) {
			return null;
		}
		return list.get(random.nextInt(list.size()));
	}

	/**
	 * Troca as lacunas de um trecho pelos valores. Os valores são textos do jogo (Component), não só
	 * palavras: um nome de item ou de mob vai como "texto traduzível", que o cliente mostra no idioma do
	 * jogador (ex.: "Pedregulho" em português, "Cobblestone" em inglês).
	 *
	 * <p>Lacuna sem valor fica como está no texto (ex.: "{xyz}"), para o erro aparecer no livro e no teste.
	 *
	 * @param template o trecho, com lacunas entre chaves (ex.: "Derrotei {count} monstros.")
	 * @param values   lacuna (sem as chaves) → valor
	 * @return o texto pronto
	 */
	public static MutableComponent fill(String template, Map<String, Component> values) {
		MutableComponent result = Component.empty();
		int index = 0;
		while (index < template.length()) {
			int open = template.indexOf('{', index);
			int close = open < 0 ? -1 : template.indexOf('}', open);
			if (open < 0 || close < 0) {
				result.append(template.substring(index));
				break;
			}
			result.append(template.substring(index, open));
			Component value = values.get(template.substring(open + 1, close));
			result.append(value != null ? value : Component.literal(template.substring(open, close + 1)));
			index = close + 1;
		}
		return result;
	}
}
