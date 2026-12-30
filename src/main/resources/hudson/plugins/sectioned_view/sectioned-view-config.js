Behaviour.specify(".sectioned-view-tree__button", "sectioned-view__button", 0, function(btn) {
  btn.addEventListener("click", function(evt) {
    const container = btn.closest(".sectioned-view-tree__container");
    if (container) {
      const labelList = container.querySelector(".sectioned-view-tree");
      if (labelList) {
        labelList.classList.toggle("jenkins-hidden");
        if (btn.dataset.hidden === "true") {
          btn.dataset.hidden = "false";
        } else {
          btn.dataset.hidden = "true";
        }
      }
    }
  });
});

Behaviour.specify(".sectioned-view-picker", "sectioned-view-picker", 0, function (picker) {
  const items = Array.from(picker.querySelectorAll(".sectioned-view-picker__item"));
  const count = picker.querySelector(".sectioned-view-picker__count");
  // the ticked ones first, so that they are not lost in a long list
  const list = picker.querySelector(".sectioned-view-picker__list");
  const firstUnticked = items.find((item) => !item.querySelector("input").checked);
  items.filter((item) => item.querySelector("input").checked).forEach((item) => list.insertBefore(item, firstUnticked || null));
  const update = () => {
    const selected = items.filter((item) => item.querySelector("input").checked).length;
    count.textContent = selected + " of " + items.length + " selected";
  };
  picker.querySelector("input[type=search]").addEventListener("input", (event) => {
    const text = event.target.value.trim().toLowerCase();
    items.forEach((item) => {
      item.hidden = !item.textContent.toLowerCase().includes(text);
    });
  });
  picker.addEventListener("change", update);
  update();
});
