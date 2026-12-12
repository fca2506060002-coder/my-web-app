(() => {
    const trialList = document.getElementById('trial-list');
    const loadMoreButton = document.getElementById('load-more');
    const statusMessage = document.getElementById('trial-list-status');

    if (!(trialList instanceof HTMLUListElement)
            || !(loadMoreButton instanceof HTMLButtonElement)
            || !(statusMessage instanceof HTMLElement)) {
        return;
    }

    let requestInFlight = false;

    loadMoreButton.addEventListener('click', async () => {
        if (requestInFlight || loadMoreButton.disabled) {
            return;
        }

        const createdAt = trialList.dataset.nextCreatedAt;
        const id = trialList.dataset.nextId;
        if (trialList.dataset.hasMore !== 'true' || !createdAt || !id) {
            loadMoreButton.hidden = true;
            return;
        }

        requestInFlight = true;
        loadMoreButton.disabled = true;
        trialList.setAttribute('aria-busy', 'true');
        statusMessage.textContent = '陬∝愛繧定ｪｭ縺ｿ霎ｼ縺ｿ荳ｭ縺ｧ縺吶・;

        try {
            const query = new URLSearchParams({ createdAt, id });
            const response = await fetch(`/trials/newest?${query}`, {
                headers: { Accept: 'text/html' }
            });
            if (!response.ok) {
                throw new Error('The next page request failed.');
            }

            const contentType = response.headers.get('Content-Type');
            if (!contentType || !contentType.toLowerCase().startsWith('text/html')) {
                throw new Error('The next page response was not HTML.');
            }

            const documentFragment = new DOMParser().parseFromString(
                await response.text(),
                'text/html'
            );
            const nextTrialList = documentFragment.getElementById('trial-list');
            if (!(nextTrialList instanceof HTMLUListElement)) {
                throw new Error('The next page response did not contain a trial list.');
            }

            const hasMore = nextTrialList.dataset.hasMore;
            const nextCreatedAt = nextTrialList.dataset.nextCreatedAt ?? '';
            const nextId = nextTrialList.dataset.nextId ?? '';
            if (hasMore !== 'true' && hasMore !== 'false') {
                throw new Error('The next page response had invalid pagination metadata.');
            }
            if (hasMore === 'true'
                    && (!nextCreatedAt || !/^[1-9]\d*$/.test(nextId))) {
                throw new Error('The next page response had an invalid cursor.');
            }

            const cards = Array.from(nextTrialList.children)
                .filter((element) => element instanceof HTMLLIElement
                    && element.classList.contains('trial-card'));
            if (hasMore === 'true' && cards.length === 0) {
                throw new Error('The next page response was empty but indicated more data.');
            }

            const cardsToAppend = document.createDocumentFragment();
            for (const card of cards) {
                cardsToAppend.append(document.importNode(card, true));
            }
            trialList.append(cardsToAppend);

            trialList.dataset.nextCreatedAt = nextCreatedAt;
            trialList.dataset.nextId = nextId;
            trialList.dataset.hasMore = hasMore;
            loadMoreButton.hidden = hasMore === 'false';
            statusMessage.textContent = cards.length > 0
                ? `${cards.length}莉ｶ縺ｮ陬∝愛繧定ｿｽ蜉縺励∪縺励◆縲Ａ
                : '霑ｽ蜉縺ｮ陬∝愛縺ｯ縺ゅｊ縺ｾ縺帙ｓ縲・;
        } catch {
            statusMessage.textContent =
                '陬∝愛荳隕ｧ繧定ｪｭ縺ｿ霎ｼ繧√∪縺帙ｓ縺ｧ縺励◆縲よ凾髢薙ｒ縺翫＞縺ｦ蜀榊ｺｦ縺願ｩｦ縺励￥縺縺輔＞縲・;
        } finally {
            requestInFlight = false;
            loadMoreButton.disabled = false;
            trialList.removeAttribute('aria-busy');
        }
    });
})();

(() => {
    const focusId = new URLSearchParams(window.location.search).get('focus');
    if (!focusId || !/^like-[1-9]\d*$/.test(focusId)) return;
    document.getElementById(focusId)?.scrollIntoView({ block: 'center' });
})();

document.addEventListener('submit', async (event) => {
    const form = event.target;
    if (!(form instanceof HTMLFormElement) || !form.matches('.post-actions form, form.like-form')) return;
    event.preventDefault();
    const button = form.querySelector('.like-button');
    const heart = form.querySelector('.like-heart');
    const count = form.querySelector('.action-count');
    const likedInput = form.querySelector('input[name="liked"]');
    if (!button || !heart || !count || !likedInput || button.disabled) return;
    const wasLiked = button.getAttribute('aria-pressed') === 'true';
    button.disabled = true;
    try {
        const response = await fetch(form.action, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'X-Requested-With': 'XMLHttpRequest' },
            body: new URLSearchParams(new FormData(form))
        });
        if (!response.ok) throw new Error('like request failed');
        const result = await response.json();
        const isLiked = result.liked === true;
        const amount = Number.parseInt(count.textContent, 10) || 0;
        count.textContent = String(Math.max(0, amount + (isLiked === wasLiked ? 0 : (isLiked ? 1 : -1))));
        likedInput.value = String(!isLiked);
        button.setAttribute('aria-pressed', String(isLiked));
        button.setAttribute('aria-label', isLiked ? '縺・＞縺ｭ繧定ｧ｣髯､' : '縺・＞縺ｭ縺吶ｋ');
        button.classList.toggle('is-liked', isLiked);
        heart.textContent = isLiked ? '笙･' : '笙｡';
    } catch {
        const status = document.getElementById('trial-list-status');
        if (status) status.textContent = '縺・＞縺ｭ繧呈峩譁ｰ縺ｧ縺阪∪縺帙ｓ縺ｧ縺励◆縲ょ・蠎ｦ縺願ｩｦ縺励￥縺縺輔＞縲・;
    } finally {
        button.disabled = false;
    }
});
