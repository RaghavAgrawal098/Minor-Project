(function () {
    "use strict";

    var dataEl = document.getElementById("attempt-data");
    if (!dataEl) return;
    var data = JSON.parse(dataEl.textContent);

    var csrfToken = document.querySelector('meta[name="csrf-token"]').getAttribute("content");

    // Clock-skew correction: everything the timer shows is derived from the
    // server's deadline and the server's clock at page load, never the
    // browser's own idea of "now" alone.
    var deadline = new Date(data.deadlineAt).getTime();
    var serverTimeAtLoad = new Date(data.serverTime).getTime();
    var clientTimeAtLoad = Date.now();
    var skew = serverTimeAtLoad - clientTimeAtLoad; // add to client time to estimate server time

    var questionIds = data.questionIds;
    var currentIndex = 0;

    var timeRemainingEl = document.getElementById("time-remaining");
    var saveStatusEl = document.getElementById("save-status");
    var submitForm = document.getElementById("submit-form");
    var submitErrorEl = document.getElementById("submit-error");

    function estimatedServerNow() {
        return Date.now() + skew;
    }

    function formatRemaining(ms) {
        if (ms < 0) ms = 0;
        var totalSeconds = Math.floor(ms / 1000);
        var hours = Math.floor(totalSeconds / 3600);
        var minutes = Math.floor((totalSeconds % 3600) / 60);
        var seconds = totalSeconds % 60;
        var pad = function (n) { return n < 10 ? "0" + n : "" + n; };
        return (hours > 0 ? hours + ":" : "") + pad(minutes) + ":" + pad(seconds);
    }

    function showQuestion(index) {
        if (index < 0 || index >= questionIds.length) return;
        currentIndex = index;
        document.querySelectorAll(".question-item").forEach(function (el) {
            el.hidden = true;
        });
        var qid = questionIds[index];
        var target = document.getElementById("question-" + qid);
        if (target) target.hidden = false;

        document.querySelectorAll(".nav-jump").forEach(function (btn) {
            btn.classList.toggle("current", parseInt(btn.getAttribute("data-qid"), 10) === qid);
        });
    }

    document.querySelectorAll(".nav-jump").forEach(function (btn, idx) {
        btn.addEventListener("click", function () {
            showQuestion(idx);
        });
    });

    document.querySelectorAll(".nav-prev").forEach(function (btn) {
        btn.addEventListener("click", function () {
            showQuestion(currentIndex - 1);
        });
    });

    document.querySelectorAll(".nav-next").forEach(function (btn) {
        btn.addEventListener("click", function () {
            showQuestion(currentIndex + 1);
        });
    });

    function setSaveStatus(state) {
        saveStatusEl.classList.remove("saved", "error");
        if (state === "saving") {
            saveStatusEl.textContent = "Saving…";
        } else if (state === "saved") {
            saveStatusEl.textContent = "Saved";
            saveStatusEl.classList.add("saved");
        } else if (state === "error") {
            saveStatusEl.textContent = "Not saved — will retry";
            saveStatusEl.classList.add("error");
        } else {
            saveStatusEl.textContent = "";
        }
    }

    // Serialize answer saves so rapid changes cannot be persisted out of order.
    // Track failed saves so an attempt cannot be submitted while an answer is
    // known not to have reached the server.
    var saveQueue = Promise.resolve();
    var failedAnswers = new Set();
    var submissionStarted = false;

    function saveAnswer(questionId, optionId) {
        setSaveStatus("saving");
        saveQueue = saveQueue.then(function () {
            return fetch(data.urls.answer, {
                method: "POST",
                headers: {
                    "Content-Type": "application/json",
                    "X-CSRFToken": csrfToken,
                },
                body: JSON.stringify({ question_id: questionId, option_id: optionId }),
            }).then(function (response) {
                if (response.status === 409) {
                    window.location.href = data.urls.result;
                    throw new Error("attempt finalised");
                }
                if (!response.ok) throw new Error("save failed");
                failedAnswers.delete(questionId);
                var btn = document.querySelector('.nav-jump[data-qid="' + questionId + '"]');
                if (btn) btn.classList.add("answered");
            }).catch(function (error) {
                if (error.message === "attempt finalised") throw error;
                failedAnswers.add(questionId);
                setSaveStatus("error");
            });
        });
        return saveQueue.then(function () {
            if (failedAnswers.size === 0) setSaveStatus("saved");
        });
    }

    document.querySelectorAll(".answer-input").forEach(function (input) {
        input.addEventListener("change", function () {
            saveAnswer(parseInt(input.getAttribute("data-qid"), 10), parseInt(input.value, 10));
        });
    });

    function disableSubmitButton(disabled) {
        submitForm.querySelectorAll('button[type="submit"], input[type="submit"]').forEach(function (button) {
            button.disabled = disabled;
        });
    }

    function submitAfterSaves() {
        if (submissionStarted) return;
        submissionStarted = true;
        disableSubmitButton(true);
        submitErrorEl.hidden = true;
        saveQueue.then(function () {
            if (failedAnswers.size > 0) {
                submissionStarted = false;
                disableSubmitButton(false);
                submitErrorEl.hidden = false;
                submitErrorEl.textContent = "Some answers could not be saved. Re-select those answers to retry before submitting.";
                setSaveStatus("error");
                return;
            }
            submitForm.submit();
        }).catch(function () {
            // The attempt was finalised server-side; the result redirect is underway.
            submissionStarted = false;
        });
    }

    submitForm.addEventListener("submit", function (event) {
        event.preventDefault();
        if (submissionStarted) return;
        if (!window.confirm("Submit the examination now? You will not be able to change your answers afterwards.")) return;
        submitAfterSaves();
    });

    // Countdown display, ticking locally but anchored to the server clock.
    function tick() {
        var remaining = deadline - estimatedServerNow();
        timeRemainingEl.textContent = formatRemaining(remaining);
        timeRemainingEl.classList.toggle("low-time", remaining < 60000);
        if (remaining <= 0 && !submissionStarted) {
            submitErrorEl.hidden = false;
            submitErrorEl.textContent = "Time is up — submitting your examination.";
            // At expiry skip confirmation, but wait for queued answer saves.
            submissionStarted = true;
            disableSubmitButton(true);
            saveQueue.then(function () {
                submitForm.submit();
            }).catch(function () {
                submitForm.submit();
            });
        }
    }
    tick();
    var tickInterval = setInterval(tick, 1000);

    // Resync with the server periodically: catches server-side expiry,
    // clock drift, and lets a second tab/device's submission redirect us
    // to the result page too.
    function poll() {
        fetch(data.urls.status, { headers: { "X-CSRFToken": csrfToken } })
            .then(function (response) {
                if (!response.ok) return null;
                return response.json();
            })
            .then(function (body) {
                if (!body) return;
                if (body.status !== "in_progress") {
                    clearInterval(tickInterval);
                    window.location.href = data.urls.result;
                    return;
                }
                deadline = new Date(body.deadline_at).getTime();
                serverTimeAtLoad = new Date(body.server_time).getTime();
                clientTimeAtLoad = Date.now();
                skew = serverTimeAtLoad - clientTimeAtLoad;
            })
            .catch(function () {
                // Temporary network failure: keep the locally-estimated
                // timer running and try again on the next interval.
            });
    }
    setInterval(poll, 20000);

    showQuestion(0);
})();
