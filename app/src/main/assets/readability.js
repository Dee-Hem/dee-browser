/*
 * Compact reader-mode extractor bundled with Dee Browser.
 * Exposes window.Readability with a parse() method returning
 * { title, byline, content, length }. It scores candidate containers by
 * paragraph text length and link density, then strips chrome and scripts.
 */
(function () {
    function textLength(el) {
        var text = el.innerText || el.textContent || '';
        return text.replace(/\s+/g, ' ').trim().length;
    }

    function linkDensity(el) {
        var total = textLength(el);
        if (total === 0) return 0;
        var links = el.querySelectorAll('a');
        var linkLength = 0;
        for (var i = 0; i < links.length; i++) {
            linkLength += textLength(links[i]);
        }
        return linkLength / total;
    }

    function score(el) {
        var blocks = el.querySelectorAll('p, pre, blockquote, li');
        var total = 0;
        for (var i = 0; i < blocks.length; i++) {
            var length = textLength(blocks[i]);
            if (length < 20) continue;
            total += Math.min(length, 600);
        }
        var penalty = 1 - Math.min(linkDensity(el), 0.9);
        total = total * penalty;
        var tag = el.tagName ? el.tagName.toLowerCase() : '';
        if (tag === 'article') total *= 1.4;
        if (tag === 'main') total *= 1.25;
        if (el.getAttribute && el.getAttribute('role') === 'main') total *= 1.2;
        return total;
    }

    function bestCandidate(doc) {
        var candidates = doc.querySelectorAll('article, main, [role=main], div, section, td');
        var best = null;
        var bestScore = 0;
        for (var i = 0; i < candidates.length; i++) {
            var el = candidates[i];
            if (!el || !el.parentNode) continue;
            var value = score(el);
            if (value > bestScore) {
                bestScore = value;
                best = el;
            }
        }
        return { el: best, score: bestScore };
    }

    function clean(node) {
        var junk = node.querySelectorAll(
            'script, style, nav, aside, footer, header, form, noscript, iframe, svg,' +
            'button, input, select, textarea, .share, .sharing, .social, .comments,' +
            ' .related, .newsletter, .subscribe, .ad, .ads, [aria-hidden=true]'
        );
        for (var i = junk.length - 1; i >= 0; i--) {
            if (junk[i].parentNode) junk[i].parentNode.removeChild(junk[i]);
        }
        var images = node.querySelectorAll('img');
        for (var j = 0; j < images.length; j++) {
            var img = images[j];
            var src = img.getAttribute('src') || img.getAttribute('data-src') || '';
            if (!src) {
                if (img.parentNode) img.parentNode.removeChild(img);
                continue;
            }
            try {
                img.setAttribute('src', new URL(src, document.baseURI).href);
            } catch (e) {
            }
            img.setAttribute('loading', 'lazy');
        }
        var all = node.querySelectorAll('*');
        for (var k = 0; k < all.length; k++) {
            var el = all[k];
            el.removeAttribute('class');
            el.removeAttribute('id');
            el.removeAttribute('style');
            el.removeAttribute('onclick');
            el.removeAttribute('width');
            el.removeAttribute('height');
        }
    }

    function Readability(root, options) {
        this.root = root || document;
        this.options = options || {};
    }

    Readability.prototype.parse = function () {
        try {
            var doc = this.root;
            var title = '';
            var ogTitle = doc.querySelector('meta[property="og:title"]');
            if (ogTitle) title = ogTitle.getAttribute('content') || '';
            var byline = '';
            var author = doc.querySelector('meta[name="author"]');
            if (author) byline = author.getAttribute('content') || '';
            if (!byline) {
                var bylineEl = doc.querySelector('.byline, .author, [rel=author]');
                if (bylineEl) byline = (bylineEl.innerText || '').trim();
            }
            var found = bestCandidate(doc);
            var container;
            if (found.el && found.score > 400) {
                container = found.el.cloneNode(true);
            } else if (doc.body) {
                container = doc.body.cloneNode(true);
            } else {
                return null;
            }
            clean(container);
            if (!title) {
                var h1 = doc.querySelector('h1');
                title = h1 ? (h1.innerText || '').trim() : (doc.title || '');
            }
            var content = container.innerHTML || '';
            var plain = content.replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim();
            if (plain.length < 200) return null;
            return {
                title: title,
                byline: byline,
                content: content,
                length: plain.length,
                excerpt: plain.substring(0, 200)
            };
        } catch (e) {
            return null;
        }
    };

    window.Readability = window.Readability || Readability;
})();
