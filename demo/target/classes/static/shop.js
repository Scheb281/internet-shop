"use strict";

const byId = (id) => document.getElementById(id);
const products = new Map();
const cart = new Map();
const catalogList = byId("products");
const cartList = byId("cart-items");
const checkout = byId("checkout");
const checkoutButton = checkout.querySelector("button");
const customerInput = byId("customer");
const search = byId("order-search");
const searchButton = search.querySelector("button");
const searchMode = byId("search-mode");
const searchValue = byId("search-value");
const orderResults = byId("order-results");
const money = new Intl.NumberFormat("ru-RU", {
    style: "currency", currency: "RUB", minimumFractionDigits: 0, maximumFractionDigits: 2
});
const dateTime = new Intl.DateTimeFormat("ru-RU", { dateStyle: "medium", timeStyle: "short" });
let submitting = false;

function element(tag, text, className) {
    const node = document.createElement(tag);
    if (text !== undefined) node.textContent = text;
    if (className) node.className = className;
    return node;
}

function message(target, text, state = "") {
    const status = byId(target);
    status.textContent = text;
    status.dataset.state = state;
}

async function request(path, options) {
    let response;
    try {
        response = await fetch(path, options);
    } catch {
        throw new Error("Не удалось связаться с магазином.");
    }
    const data = await response.json().catch(() => null);
    if (!response.ok) {
        const error = new Error(data?.error || "Не удалось выполнить запрос.");
        error.status = response.status;
        throw error;
    }
    return data;
}

function action(label, text, onClick) {
    const button = element("button", text);
    button.type = "button";
    button.setAttribute("aria-label", label);
    button.addEventListener("click", onClick);
    return button;
}

function changeQuantity(product, delta, direction) {
    const quantity = (cart.get(product.id) || 0) + delta;
    if (submitting || quantity < 0 || (delta > 0 && quantity > product.stock)) return;
    if (quantity === 0) cart.delete(product.id);
    else cart.set(product.id, quantity);
    renderCart();
    if (direction === "catalog") return;
    const preferred = cartList.querySelector('[data-action="' + direction + product.id + '"]');
    const decrease = cartList.querySelector('[data-action="minus' + product.id + '"]');
    const add = catalogList.querySelector('[data-product="' + product.id + '"]');
    if (preferred && !preferred.disabled) preferred.focus();
    else if (decrease) decrease.focus();
    else add?.focus();
}

function renderCatalog() {
    catalogList.replaceChildren();
    for (const product of products.values()) {
        const row = element("li", undefined, "product");
        const add = action("Добавить «" + product.name + "»", "В корзину", () =>
            changeQuantity(product, 1, "catalog"));
        add.dataset.product = product.id;
        const stock = product.stock > 0 ? "В наличии " + product.stock + " шт." : "Нет в наличии";
        row.append(element("h3", product.name), element("span", money.format(product.price), "price"),
            element("span", stock, "muted"), add);
        catalogList.append(row);
    }
}

function renderCart() {
    cartList.replaceChildren();
    let total = 0;
    let available = true;
    for (const [id, quantity] of cart) {
        const product = products.get(id);
        if (quantity > product.stock) available = false;
        total += product.price * quantity;
        const row = element("li");
        const controls = element("div", undefined, "quantity");
        const minus = action("Уменьшить количество «" + product.name + "»", "−", () =>
            changeQuantity(product, -1, "minus"));
        const plus = action("Увеличить количество «" + product.name + "»", "+", () =>
            changeQuantity(product, 1, "plus"));
        minus.dataset.action = "minus" + id;
        plus.dataset.action = "plus" + id;
        minus.disabled = submitting;
        plus.disabled = submitting || quantity >= product.stock;
        controls.append(minus, element("span", quantity), plus);
        row.append(element("span", product.name), controls);
        cartList.append(row);
    }
    for (const button of catalogList.querySelectorAll("button")) {
        const id = Number(button.dataset.product);
        button.disabled = submitting || (cart.get(id) || 0) >= products.get(id).stock;
    }
    byId("cart-empty").hidden = cart.size > 0;
    byId("cart-total").textContent = money.format(total);
    checkoutButton.disabled = submitting || cart.size === 0 || !available;
}

async function loadCatalog() {
    try {
        const catalog = await request("/products");
        products.clear();
        for (const product of catalog) products.set(product.id, product);
        for (const id of cart.keys()) {
            if (!products.has(id)) cart.delete(id);
        }
        byId("catalog-status").hidden = catalog.length > 0;
        message("catalog-status", "В каталоге пока нет товаров.");
        renderCatalog();
        renderCart();
    } catch (error) {
        byId("catalog-status").hidden = false;
        message("catalog-status", error.message, "error");
    }
}

async function submitOrder(event) {
    event.preventDefault();
    if (checkoutButton.disabled) return;
    const customer = customerInput.value.trim();
    if (!customer) {
        message("checkout-status", "Укажите имя покупателя.", "error");
        customerInput.focus();
        return;
    }
    submitting = true;
    renderCart();
    message("checkout-status", "Оформляем заказ…");
    try {
        // Отправляем номера товаров и количество. Цены сервер берёт из базы.
        const items = Array.from(cart, ([productId, quantity]) => ({ productId, quantity }));
        const order = await request("/orders", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ customer, items })
        });
        cart.clear();
        message("checkout-status", "Заказ №" + order.orderId + " оформлен · " + money.format(order.total), "success");
        await loadCatalog();
    } catch (error) {
        message("checkout-status", error.message, "error");
        if (error.status === 404 || error.status === 409) await loadCatalog();
    } finally {
        submitting = false;
        renderCart();
    }
}

function updateSearchField() {
    const byNumber = searchMode.value === "id";
    byId("search-label").textContent = byNumber ? "Номер заказа" : "Имя покупателя";
    searchValue.inputMode = byNumber ? "numeric" : "text";
    searchValue.value = "";
    searchValue.focus();
}

function renderOrders(orders) {
    for (const order of orders) {
        const card = element("li", undefined, "order-result");
        card.append(element("h3", "Заказ №" + order.id + " · " + money.format(order.total)));
        const createdAt = order.createdAt ? new Date(order.createdAt) : null;
        const dateLabel = createdAt && !Number.isNaN(createdAt.getTime()) ? " · " + dateTime.format(createdAt) : "";
        card.append(element("p", order.customer + dateLabel, "muted"));
        const items = element("ul", undefined, "order-items");
        for (const item of order.items) {
            const name = products.get(item.productId)?.name || "Товар №" + item.productId;
            const row = element("li");
            row.append(element("span", name), element("span", item.quantity + " × " + money.format(item.priceAtMoment)));
            items.append(row);
        }
        card.append(items);
        orderResults.append(card);
    }
}

async function searchOrders(event) {
    event.preventDefault();
    if (searchButton.disabled) return;
    const value = searchValue.value.trim();
    const byNumber = searchMode.value === "id";
    if (!value || (byNumber && !/^[1-9][0-9]*$/.test(value))) {
        message("search-status", byNumber ? "Введите номер заказа." : "Введите имя покупателя.", "error");
        return;
    }
    orderResults.replaceChildren();
    searchButton.disabled = true;
    message("search-status", "Ищем заказы…");
    try {
        const orders = byNumber
            ? [await request("/orders/" + encodeURIComponent(value))]
            : await request("/orders?customer=" + encodeURIComponent(value));
        renderOrders(orders);
        message("search-status", orders.length === 0 ? "Заказы не найдены." : "");
    } catch (error) {
        message("search-status", error.message, "error");
    } finally {
        searchButton.disabled = false;
    }
}

checkout.addEventListener("submit", submitOrder);
searchMode.addEventListener("change", updateSearchField);
search.addEventListener("submit", searchOrders);
loadCatalog();
