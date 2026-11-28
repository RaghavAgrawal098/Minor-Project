document.addEventListener("DOMContentLoaded", function () {
    var addButton = document.getElementById("add-option");
    if (!addButton) return;

    var rows = Array.prototype.slice.call(document.querySelectorAll("#option-rows .option-row"));

    function nextHiddenRow() {
        return rows.find(function (row) {
            return row.hasAttribute("hidden");
        });
    }

    function updateButtonState() {
        if (!nextHiddenRow()) {
            addButton.disabled = true;
            addButton.textContent = "Maximum of 6 options reached";
        }
    }

    addButton.addEventListener("click", function () {
        var row = nextHiddenRow();
        if (row) {
            row.removeAttribute("hidden");
        }
        updateButtonState();
    });

    updateButtonState();
});
