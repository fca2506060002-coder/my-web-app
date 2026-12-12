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
        statusMessage.textContent = '裁判を読み込み中です。';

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
                ? `${cards.length}件の裁判を追加しました。`
                : '追加の裁判はありません。';
        } catch {
            statusMessage.textContent =
                '裁判一覧を読み込めませんでした。時間をおいて再度お試しください。';
        } finally {
            requestInFlight = false;
            loadMoreButton.disabled = false;
            trialList.removeAttribute('aria-busy');
        }
    });
})();
