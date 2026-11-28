document.addEventListener("DOMContentLoaded", function () {
    document.querySelectorAll(".confirm-form").forEach(function (form) {
        form.addEventListener("submit", function (event) {
            var message = form.getAttribute("data-confirm") || "Are you sure?";
            if (!window.confirm(message)) {
                event.preventDefault();
            }
        });
    });
});
