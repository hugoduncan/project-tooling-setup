(ns hugoduncan.release.readme
  "Pure rendering of maintained release coordinates in README text."
  (:require [clojure.string :as str]))

(defn- region [text label]
  (let [start (str "<!-- release-" label ":start -->")
        end (str "<!-- release-" label ":end -->")
        begins (str/index-of text start)
        ends (str/index-of text end)]
    (when-not (and begins ends
                   (< begins ends)
                   (nil? (str/index-of text start (inc begins)))
                   (nil? (str/index-of text end (inc ends))))
      (throw (ex-info "README requires one ordered marker pair per release region"
                      {:region label})))
    {:start begins :body (+ begins (count start)) :end ends}))

(defn render
  "Replace only the two marked bodies, without claiming publication."
  [text {:keys [lib readme]} version]
  (let [status (region text "status")
        install (region text "install")
        [left right] (sort-by :start [status install])
        opts (:jvm-opts readme)
        coordinates (str "{:deps {" lib " {:mvn/version " (pr-str version) "}}"
                         (when (seq opts)
                           (str "\n :aliases {:dev {:jvm-opts " (pr-str opts) "}}"))
                         "}")]
    (when-not (< (:end left) (:start right))
      (throw (ex-info "README release regions must not overlap" {})))
    (reduce (fn [result [bounds body]]
              (str (subs result 0 (:body bounds)) "\n" body "\n"
                   (subs result (:end bounds))))
            text
            (sort-by (comp :start first) >
                     [[status (str "Release " version " coordinates are prepared. Use them only after this\n"
                                   "version is published by the release workflow.")]
                      [install (str "After version " version " is published, add these Clojars coordinates to\n"
                                    "your application's `deps.edn`:\n\n```clojure\n"
                                    coordinates "\n```")]]))))
