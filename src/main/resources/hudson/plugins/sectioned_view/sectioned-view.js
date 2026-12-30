// collapsible sections; the choice is kept in this browser, per view and section
Behaviour.specify(".sectioned-view-header__toggle", "sectioned-view-toggle", 0, function (button) {
  const section = button.closest(".sectioned-view-section");
  const key = "sectioned-view:" + location.pathname + "#" + section.id;
  const set = (collapsed) => {
    section.classList.toggle("sectioned-view-section--collapsed", collapsed);
    button.setAttribute("aria-expanded", !collapsed);
  };
  set(localStorage.getItem(key) === "collapsed" && location.hash !== "#" + section.id);
  button.addEventListener("click", () => {
    const collapsed = button.getAttribute("aria-expanded") === "true";
    set(collapsed);
    if (collapsed) {
      localStorage.setItem(key, "collapsed");
    } else {
      localStorage.removeItem(key);
    }
  });
});
