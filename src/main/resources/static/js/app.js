document.addEventListener("DOMContentLoaded", () => {
    const toggle = document.querySelector("[data-menu-toggle]");
    const menu = document.querySelector("[data-main-menu]");

    if (toggle && menu) {
        toggle.addEventListener("click", () => {
            menu.classList.toggle("open");
        });
    }

    document.querySelectorAll("[data-alert-close]")
        .forEach((button) => {
            button.addEventListener("click", () => {
                button.closest("[data-alert]")?.remove();
            });
        });

    document.querySelectorAll("form[data-confirm]")
        .forEach((form) => {
            form.addEventListener("submit", (event) => {
                const message = form.dataset.confirm;

                if (message && !window.confirm(message)) {
                    event.preventDefault();
                }
            });
        });
});
