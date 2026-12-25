package com.example.fausto_importados_api.services;

import com.example.fausto_importados_api.dto.campaign.CollectionInput;
import com.example.fausto_importados_api.dto.validation.FieldChecks;
import com.example.fausto_importados_api.model.Discount;
import com.example.fausto_importados_api.model.enums.DiscountType;
import com.example.fausto_importados_api.repository.ProductRepository;
import com.example.fausto_importados_api.repository.ProductRepository.ProductPrice;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Confere as coleções de uma campanha e os produtos delas (contrato da API, §4.3). */
@Component
public class CampaignCollectionValidator {

    private static final int MAX_COLLECTIONS = 8;
    private static final int MAX_PRODUCTS = 60;
    private static final int MAX_TITLE = 60;
    private static final int MAX_SLUG = 40;
    private static final BigDecimal MIN_PERCENT = BigDecimal.ONE;
    private static final BigDecimal MAX_PERCENT = BigDecimal.valueOf(90);
    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    private final ProductRepository products;

    public CampaignCollectionValidator(ProductRepository products) {
        this.products = products;
    }

    /**
     * @param ownIds ids das coleções que a campanha já tem
     * @return as coleções normalizadas, na ordem de exibição e numeradas de 0 em diante (só vale se não houver erros)
     */
    public List<CollectionInput> collections(List<CollectionInput> input, Set<UUID> ownIds, FieldChecks checks) {
        if (input == null) {
            return List.of();
        }
        if (input.size() > MAX_COLLECTIONS) {
            checks.reject("collections", "Use no máximo " + MAX_COLLECTIONS + " coleções.");
            return List.of();
        }
        Map<UUID, BigDecimal> prices = productPrices(input);
        Set<UUID> seenIds = new HashSet<>();
        Set<String> seenSlugs = new HashSet<>();

        List<CollectionInput> checked = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            String path = "collections[" + i + "]";
            CollectionInput item = input.get(i);
            if (item == null) {
                checks.reject(path, "Item vazio.");
                continue;
            }
            if (item.id() != null) {
                if (!ownIds.contains(item.id())) {
                    checks.reject(path + ".id", "Coleção não encontrada nesta campanha.");
                } else if (!seenIds.add(item.id())) {
                    checks.reject(path + ".id", "Esta coleção está repetida.");
                }
            }
            checked.add(new CollectionInput(
                    item.id(),
                    checks.requiredText(path + ".title", item.title(), MAX_TITLE),
                    slug(path + ".slug", item.slug(), seenSlugs, checks),
                    position(path + ".position", item.position(), i, checks),
                    collectionDiscount(path + ".discount", item, prices, checks),
                    products(path + ".products", item.products(), prices, checks)));
        }
        return inOrder(checked, CollectionInput::position,
                (c, position) -> new CollectionInput(c.id(), c.title(), c.slug(), position, c.discount(), c.products()));
    }

    private String slug(String field, String value, Set<String> seen, FieldChecks checks) {
        String slug = FieldChecks.blankToNull(value);
        if (slug == null) {
            checks.reject(field, "Preencha este campo.");
        } else if (slug.length() > MAX_SLUG) {
            checks.reject(field, "Use no máximo " + MAX_SLUG + " caracteres.");
        } else if (!SLUG.matcher(slug).matches()) {
            checks.reject(field, "Use letras minúsculas sem acento, números e hífens (ex.: ofertas-natal).");
        } else if (!seen.add(slug)) {
            checks.reject(field, "Já existe outra coleção com este identificador.");
        }
        return slug;
    }

    private List<CollectionInput.Product> products(
            String path, List<CollectionInput.Product> input, Map<UUID, BigDecimal> prices, FieldChecks checks
    ) {
        if (input == null) {
            return List.of();
        }
        if (input.size() > MAX_PRODUCTS) {
            checks.reject(path, "Use no máximo " + MAX_PRODUCTS + " produtos por coleção.");
            return List.of();
        }
        Set<UUID> seen = new HashSet<>();
        List<CollectionInput.Product> checked = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            String itemPath = path + "[" + i + "]";
            CollectionInput.Product item = input.get(i);
            if (item == null) {
                checks.reject(itemPath, "Item vazio.");
                continue;
            }
            UUID id = item.productId();
            if (id == null) {
                checks.reject(itemPath + ".productId", "Escolha o produto.");
            } else if (!prices.containsKey(id)) {
                checks.reject(itemPath + ".productId", "Produto não encontrado.");
            } else if (!seen.add(id)) {
                checks.reject(itemPath + ".productId", "Este produto já está na coleção.");
            }
            checked.add(new CollectionInput.Product(
                    id, position(itemPath + ".position", item.position(), i, checks),
                    discount(itemPath + ".discount", item.discount(), id == null ? null : prices.get(id),
                            "O desconto precisa ser menor que o preço do produto.", checks)));
        }
        return inOrder(checked, CollectionInput.Product::position,
                (p, position) -> new CollectionInput.Product(p.productId(), position, p.discount()));
    }

    /** Em reais, precisa caber em todos os produtos em que vale (os que não têm desconto próprio). */
    private static Discount collectionDiscount(
            String field, CollectionInput collection, Map<UUID, BigDecimal> prices, FieldChecks checks
    ) {
        BigDecimal lowestPrice = collection.products() == null ? null : collection.products().stream()
                .filter(p -> p != null && p.productId() != null && p.discount() == null)
                .map(p -> prices.get(p.productId()))
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);
        return discount(field, collection.discount(), lowestPrice,
                "O desconto precisa ser menor que o preço de todos os produtos da coleção.", checks);
    }

    /** @param price o preço que o desconto em reais não pode alcançar; nulo = não conferir */
    private static Discount discount(
            String field, Discount discount, BigDecimal price, String tooHigh, FieldChecks checks
    ) {
        if (discount == null) {
            return null;
        }
        BigDecimal value = discount.value();
        if (discount.type() == null) {
            checks.reject(field + ".type", "Escolha o tipo de desconto.");
        }
        if (value == null) {
            checks.reject(field + ".value", "Informe o desconto.");
        } else if (discount.type() == DiscountType.PERCENT) {
            if (value.compareTo(MIN_PERCENT) < 0 || value.compareTo(MAX_PERCENT) > 0
                    || value.stripTrailingZeros().scale() > 0) {
                checks.reject(field + ".value", "Use uma porcentagem inteira de 1 a 90.");
            }
        } else if (discount.type() == DiscountType.FIXED) {
            if (value.signum() <= 0 || !Discount.fitsTheDatabase(value)) {
                checks.reject(field + ".value", "Use um valor em reais maior que zero, com até 2 casas decimais.");
            } else if (price != null && value.compareTo(price) >= 0) {
                checks.reject(field + ".value", tooHigh);
            }
        }
        return discount;
    }

    // uma consulta para a campanha inteira; produto desativado existe e é aceito
    private Map<UUID, BigDecimal> productPrices(List<CollectionInput> input) {
        List<UUID> ids = input.stream()
                .filter(c -> c != null && c.products() != null && c.products().size() <= MAX_PRODUCTS)
                .flatMap(c -> c.products().stream())
                .filter(Objects::nonNull)
                .map(CollectionInput.Product::productId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        return ids.isEmpty() ? Map.of() : products.findPrices(ids).stream()
                .collect(Collectors.toMap(ProductPrice::id, ProductPrice::price));
    }

    private static int position(String field, Integer value, int index, FieldChecks checks) {
        if (value == null) {
            return index;
        }
        if (value < 0) {
            checks.reject(field, "Use um número a partir de 0.");
        }
        return value;
    }

    /** Ordena pela posição enviada (empate mantém a ordem da lista) e renumera em sequência. */
    private static <T> List<T> inOrder(
            List<T> items, java.util.function.ToIntFunction<T> position,
            java.util.function.BiFunction<T, Integer, T> renumber
    ) {
        List<T> sorted = items.stream().sorted(Comparator.comparingInt(position)).toList();
        return IntStream.range(0, sorted.size()).mapToObj(i -> renumber.apply(sorted.get(i), i)).toList();
    }
}
