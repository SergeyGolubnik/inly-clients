/*
 * InlyPager.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: листалка страниц во всю отведённую область с точками страниц внизу; страница перелистывается
 * жестом или извне — сменой номера текущей страницы.
 * Зачем: онбординг листается пальцем и кнопкой «Далее»; номер страницы живёт у вызывающего (ViewModel), а не
 * внутри компонента. Каждая страница получает свою высоту — по ней онбординг выбирает размер рисунка.
 * Связи: использует онбординг; аналог на iOS — системный TabView со стилем `.page`.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyMotion
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Листалка страниц с точками. `currentPage` задаёт вызывающий: его смена перелистывает страницу с анимацией,
 * а жест пользователя возвращается через `onPageChange`. `page` рисует страницу по номеру и получает высоту
 * страницы; место под точки (`InlySpacing.pageDotsInset`) страница оставляет внизу сама.
 */
@Composable
public fun InlyPager(
    pageCount: Int,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable (index: Int, pageHeight: Dp) -> Unit,
) {
    // Состояние листалки: положение прокрутки и страница, на которой она остановилась.
    val pagerState = rememberPagerState(initialPage = currentPage) { pageCount }
    // Последние значения параметров для долгоживущего эффекта ниже.
    val latestPage by rememberUpdatedState(currentPage)
    val latestOnPageChange by rememberUpdatedState(onPageChange)
    // Страницу сменили извне (кнопка «Далее»): листалка доезжает до неё.
    LaunchedEffect(currentPage) {
        if (pagerState.currentPage != currentPage) {
            pagerState.animateScrollToPage(currentPage, animationSpec = tween(InlyMotion.pageTurnMillis))
        }
    }
    // Страницу сменил жест: сообщаем вызывающему, когда листалка остановилась.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { settled ->
            if (settled != latestPage) latestOnPageChange(settled)
        }
    }
    BoxWithConstraints(modifier = modifier) {
        // Высота одной страницы — вся высота листалки.
        val pageHeight = maxHeight
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { index ->
            page(index, pageHeight)
        }
        PageDots(
            count = pageCount,
            selected = pagerState.currentPage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = InlySpacing.m),
        )
    }
}

/** Точки страниц на плашке: текущая — основным цветом текста. Украшение: TalkBack страницы листает сам. */
@Composable
private fun PageDots(count: Int, selected: Int, modifier: Modifier = Modifier) {
    // Палитра темы: плашка, текущая и остальные точки.
    val colors = InlyTheme.colors
    Row(
        modifier = modifier
            .background(colors.controlFill, InlyRadius.capsule)
            .padding(horizontal = InlySpacing.m, vertical = InlySpacing.xs)
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .size(InlySize.pageDot)
                    .background(
                        color = if (index == selected) colors.textPrimary else colors.levelMeterInactive,
                        shape = InlyRadius.circle,
                    ),
            )
        }
    }
}

@InlyPreviews
@Composable
private fun InlyPagerPreview() {
    InlyPreviewSurface {
        // Текущая страница образца.
        var current by remember { mutableIntStateOf(1) }
        // Заголовки страниц образца.
        val titles = listOf(
            R.string.onboarding_people_title,
            R.string.onboarding_invite_title,
            R.string.onboarding_privacy_title,
        )
        InlyPager(
            pageCount = titles.size,
            currentPage = current,
            onPageChange = { current = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(InlySize.illustrationMin),
        ) { index, _ ->
            InlyText(
                text = stringResource(titles[index]),
                modifier = Modifier.fillMaxWidth(),
                style = InlyTheme.typography.pageTitle,
                textAlign = TextAlign.Center,
            )
        }
    }
}
