package com.zerodha.backtester.web;

import com.zerodha.backtester.analysis.SupportResistanceService;
import com.zerodha.backtester.config.AppProperties;
import com.zerodha.backtester.data.Candle;
import com.zerodha.backtester.data.CandleSeriesService;
import com.zerodha.backtester.data.CandleStore;
import com.zerodha.backtester.data.Timeframe;
import com.zerodha.backtester.download.DownloadProgress;
import com.zerodha.backtester.download.HistoricalDownloadService;
import com.zerodha.backtester.kite.KiteAuthService;
import com.zerodha.backtester.strategy.PlaceholderStrategy;
import com.zerodha.backtester.strategy.Strategy;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

@Controller
public class AppController {

    private final KiteAuthService authService;
    private final HistoricalDownloadService downloadService;
    private final CandleStore candleStore;
    private final CandleSeriesService seriesService;
    private final SupportResistanceService supportResistanceService;
    private final AppProperties appProperties;
    private final List<Strategy> strategies;

    public AppController(
            KiteAuthService authService,
            HistoricalDownloadService downloadService,
            CandleStore candleStore,
            CandleSeriesService seriesService,
            SupportResistanceService supportResistanceService,
            AppProperties appProperties,
            List<Strategy> strategies
    ) {
        this.authService = authService;
        this.downloadService = downloadService;
        this.candleStore = candleStore;
        this.seriesService = seriesService;
        this.supportResistanceService = supportResistanceService;
        this.appProperties = appProperties;
        this.strategies = strategies;
    }

    @GetMapping("/")
    public String home(Model model) {
        populateCommon(model);
        model.addAttribute("page", "home");
        model.addAttribute("years", appProperties.getYears());
        model.addAttribute("interval", appProperties.getInterval());
        model.addAttribute("dataDir", candleStore.dataDir().toAbsolutePath());
        model.addAttribute("diskBytes", candleStore.directorySizeBytes());
        model.addAttribute("candleFile", candleStore.fileFor(appProperties.getInstrumentSymbol()).getFileName());
        return "index";
    }

    @GetMapping("/login")
    public String login(Model model) {
        if (authService.isLoggedIn()) {
            return "redirect:/";
        }
        populateCommon(model);
        model.addAttribute("page", "login");
        model.addAttribute("callbackUrl", ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/kite/callback")
                .toUriString());
        return "login";
    }

    @GetMapping("/kite/login")
    public String kiteLogin() {
        return "redirect:" + authService.loginUrl();
    }

    @GetMapping("/kite/callback")
    public String kiteCallback(
            @RequestParam(value = "request_token", required = false) String requestToken,
            @RequestParam(value = "status", required = false) String status,
            RedirectAttributes redirectAttributes
    ) {
        if (requestToken == null || requestToken.isBlank() || "error".equalsIgnoreCase(status)) {
            redirectAttributes.addFlashAttribute("error", "Zerodha login did not return a request token.");
            return "redirect:/login";
        }
        try {
            authService.exchange(requestToken);
            redirectAttributes.addFlashAttribute("message", "Access token generated. You can download candles now.");
            return "redirect:/";
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/login";
        }
    }

    @PostMapping("/kite/exchange")
    public String exchangeToken(@RequestParam("requestToken") String requestToken, RedirectAttributes redirectAttributes) {
        try {
            authService.exchange(requestToken.trim());
            redirectAttributes.addFlashAttribute("message", "Access token generated from request token.");
            return "redirect:/";
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/login";
        }
    }

    @PostMapping("/kite/logout")
    public String logout(RedirectAttributes redirectAttributes) {
        authService.logout();
        redirectAttributes.addFlashAttribute("message", "Local Kite session cleared.");
        return "redirect:/login";
    }

    @GetMapping("/download")
    public String download(Model model) {
        populateCommon(model);
        model.addAttribute("page", "download");
        model.addAttribute("progress", downloadService.progress());
        return "download";
    }

    @PostMapping("/download/start")
    public String startDownload(RedirectAttributes redirectAttributes) {
        try {
            downloadService.start();
            redirectAttributes.addFlashAttribute("message", "Download started. This can take 15–25 minutes.");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/download";
    }

    @GetMapping(value = "/api/download/progress", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public DownloadProgress.Snapshot progress() {
        return downloadService.progress();
    }

    @GetMapping(value = "/api/download/logs", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public DownloadProgress.LogBatch logs(@RequestParam(value = "since", defaultValue = "0") long since) {
        return downloadService.logs(since);
    }

    @GetMapping("/data")
    public String data(
            @RequestParam(value = "tf", defaultValue = "1m") String tf,
            @RequestParam(value = "limit", defaultValue = "400") int limit,
            Model model
    ) {
        populateCommon(model);
        model.addAttribute("page", "data");
        Timeframe timeframe = Timeframe.fromId(tf);
        String symbol = appProperties.getInstrumentSymbol();
        model.addAttribute("candles", seriesService.tail(symbol, timeframe, Math.clamp(limit, 50, 5000)));
        model.addAttribute("seriesCount", seriesService.count(symbol, timeframe));
        model.addAttribute("timeframes", Timeframe.values());
        model.addAttribute("timeframe", timeframe);
        model.addAttribute("limit", limit);
        return "data";
    }

    @GetMapping("/levels")
    public String levels(
            @RequestParam(value = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(value = "orMinutes", defaultValue = "15") int orMinutes,
            @RequestParam(value = "lookback", defaultValue = "30") int lookback,
            Model model
    ) {
        populateCommon(model);
        model.addAttribute("page", "levels");
        String symbol = appProperties.getInstrumentSymbol();

        List<LocalDate> tradingDates = supportResistanceService.tradingDates(symbol);
        LocalDate selected = date != null
                ? date
                : supportResistanceService.latestTradingDate(symbol).orElse(LocalDate.now(Timeframe.IST));
        int openingMinutes = Math.clamp(orMinutes, 1, 375);
        int lookbackSessions = Math.clamp(lookback, 5, 250);

        model.addAttribute("selectedDate", selected);
        model.addAttribute("orMinutes", openingMinutes);
        model.addAttribute("lookback", lookbackSessions);
        if (!tradingDates.isEmpty()) {
            model.addAttribute("firstTradingDate", tradingDates.get(0));
            model.addAttribute("lastTradingDate", tradingDates.get(tradingDates.size() - 1));
        }
        model.addAttribute("isTradingDay", tradingDates.contains(selected));
        model.addAttribute("analysis",
                supportResistanceService.analyze(symbol, selected, openingMinutes, lookbackSessions).orElse(null));
        return "levels";
    }

    @GetMapping("/csv")
    public String csv(@RequestParam(value = "tf", defaultValue = "5m") String tf, Model model) {
        populateCommon(model);
        model.addAttribute("page", "csv");
        Timeframe timeframe = Timeframe.fromId(tf);
        String symbol = appProperties.getInstrumentSymbol();
        model.addAttribute("timeframes", Timeframe.values());
        model.addAttribute("timeframe", timeframe);
        model.addAttribute("targetPath", candleStore.generatedFileFor(symbol, timeframe).toAbsolutePath());
        model.addAttribute("files", candleStore.generatedFiles(symbol));
        return "csv";
    }

    @PostMapping("/csv/create")
    public String createCsv(@RequestParam("tf") String tf, RedirectAttributes redirectAttributes) {
        Timeframe timeframe = Timeframe.fromId(tf);
        String symbol = appProperties.getInstrumentSymbol();
        if (!candleStore.hasData(symbol)) {
            redirectAttributes.addFlashAttribute("error", "No candles stored yet. Run the download first.");
            return "redirect:/csv?tf=" + timeframe.getId();
        }
        try {
            List<Candle> series = seriesService.series(symbol, timeframe);
            Path written = candleStore.writeSeries(symbol, timeframe, series);
            redirectAttributes.addFlashAttribute("message", "Created " + written.getFileName()
                    + " with " + String.format("%,d", series.size()) + " " + timeframe.getLabel() + " candles");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/csv?tf=" + timeframe.getId();
    }

    @GetMapping("/strategies")
    public String strategies(Model model) {
        populateCommon(model);
        model.addAttribute("page", "strategies");
        model.addAttribute("strategies", strategies);
        List<Candle> candles = candleStore.read(appProperties.getInstrumentSymbol(), 5000);
        model.addAttribute("result", new PlaceholderStrategy().run(candles));
        return "strategies";
    }

    private void populateCommon(Model model) {
        String symbol = appProperties.getInstrumentSymbol();
        model.addAttribute("loggedIn", authService.isLoggedIn());
        model.addAttribute("hasCredentials", authService.hasCredentials());
        // Not "session": Thymeleaf reserves that name for the HttpSession.
        model.addAttribute("kiteSession", authService.session());
        model.addAttribute("symbol", symbol);
        model.addAttribute("instrumentName", appProperties.getInstrumentName());
        model.addAttribute("instrumentToken", appProperties.getInstrumentToken());
        model.addAttribute("candleCount", candleStore.candleCount(symbol));
        model.addAttribute("hasFile", candleStore.hasData(symbol));
    }
}
